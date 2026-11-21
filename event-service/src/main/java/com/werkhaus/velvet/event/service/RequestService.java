package com.werkhaus.velvet.event.service;

import com.werkhaus.velvet.common.audit.LogExecutionTime;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.BusinessRuleException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.common.service.ServiceCallContext;
import com.werkhaus.velvet.event.client.GuestClient;
import com.werkhaus.velvet.event.domain.Event;
import com.werkhaus.velvet.event.domain.EventNotification;
import com.werkhaus.velvet.event.domain.EventRequest;
import com.werkhaus.velvet.event.domain.EventRequestGuest;
import com.werkhaus.velvet.event.domain.EventRequestStatus;
import com.werkhaus.velvet.event.domain.Gender;
import com.werkhaus.velvet.event.domain.Pass;
import com.werkhaus.velvet.event.domain.Passcode;
import com.werkhaus.velvet.event.domain.TicketType;
import com.werkhaus.velvet.event.notification.RequestMail;
import com.werkhaus.velvet.event.repository.EventNotificationRepository;
import com.werkhaus.velvet.event.repository.EventRepository;
import com.werkhaus.velvet.event.repository.EventRequestRepository;
import com.werkhaus.velvet.event.repository.EventTableRepository;
import com.werkhaus.velvet.event.repository.PassRepository;
import com.werkhaus.velvet.event.repository.PasscodeRepository;
import com.werkhaus.velvet.event.repository.TicketTypeRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Requests from an event's public page, and staff decisions on them.
 * <ul>
 *   <li>A guest names everyone in their group (host + friends, each with a gender and, on a
 *       ticketed event, a ticket type). Hidden types need a passcode. The event's door rules
 *       (gender mix, minimum age) are checked here.</li>
 *   <li>Staff approve (every person gets their own pass and the host is emailed all of them) or
 *       reject. Events that don't need approval are approved on the spot.</li>
 * </ul>
 * Guest profiles come from guest-service first (remote, BR-12, blacklist BR-06); then, in one
 * transaction, the event row is locked so capacity can't be oversold.
 */
@Service
public class RequestService {

    private final EventService eventService;
    private final EventRepository events;
    private final EventRequestRepository requests;
    private final PassRepository passes;
    private final EventNotificationRepository notifications;
    private final TicketTypeRepository types;
    private final PasscodeRepository codes;
    private final EventTableRepository eventTables;
    private final GuestClient guests;
    private final CurrentUser currentUser;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;

    public RequestService(EventService eventService, EventRepository events, EventRequestRepository requests,
                          PassRepository passes, EventNotificationRepository notifications, TicketTypeRepository types,
                          PasscodeRepository codes, GuestClient guests, CurrentUser currentUser,
                          ApplicationEventPublisher publisher, Clock clock, EventTableRepository eventTables) {
        this.eventTables = eventTables;
        this.eventService = eventService;
        this.events = events;
        this.requests = requests;
        this.passes = passes;
        this.notifications = notifications;
        this.types = types;
        this.codes = codes;
        this.guests = guests;
        this.currentUser = currentUser;
        this.publisher = publisher;
        this.clock = clock;
    }

    public record Person(String fullName, String phone, String email, Gender gender, UUID ticketTypeId) {
        public Person(String fullName, String phone, String email, Gender gender) {
            this(fullName, phone, email, gender, null);
        }
    }

    public record Submission(Person host, List<Person> guests, String note, String passcode, boolean ageConfirmed) {
        public Submission(Person host, List<Person> guests, String note) {
            this(host, guests, note, null, false);
        }
    }

    /** A decided or open request with its passes (once approved), the emails sent about it, and ticket names. */
    public record RequestView(EventRequest request, List<Pass> passes, List<EventNotification> emails,
                              Map<UUID, String> ticketNames, String currency) {
        public RequestView(EventRequest request, List<Pass> passes, List<EventNotification> emails) {
            this(request, passes, emails, Map.of(), null);
        }
    }

    // --- public page ---------------------------------------------------------------------------

    /**
     * Public: places not yet given out. Requests waiting for approval don't hold places, so a
     * curated event can collect more requests than it has room for and staff pick from them.
     */
    @Transactional(readOnly = true)
    public int placesLeft(Event event) {
        return Math.max(0, event.getCapacity() - passes.admitsIssued(event.getId()));
    }

    @LogExecutionTime("event.request")
    @Transactional
    public RequestView submit(String slug, Submission s) {
        Instant now = clock.instant();
        Event event = eventService.publicEvent(slug);
        if (!event.takesRequests(now)) {
            throw new ApiException(ErrorCode.CONFLICT, "This event is no longer taking requests");
        }
        int party = 1 + s.guests().size();
        if (party > event.getMaxGroupSize()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Groups of up to " + event.getMaxGroupSize() + " people",
                    Map.of("guests", "at most " + (event.getMaxGroupSize() - 1) + " people with you"));
        }
        Priced priced = price(event, s);
        UUID org = event.getOrganizationId();
        GuestClient.Guest host = profile(org, true, s.host(), "phone");
        if (host.blacklisted()) {
            throw new BusinessRuleException(ErrorCode.BR_06, "We can't take a request from this number. Please contact the venue.");
        }
        if (requests.hasLiveRequest(event.getId(), host.phone())) {
            throw new ApiException(ErrorCode.CONFLICT, "You already have a request for this event. Check your email for its status.",
                    Map.of("phone", "already has a request for this event"));
        }

        Event locked = events.lockById(event.getId()).orElseThrow();
        int left = Math.max(0, locked.getCapacity() - passes.admitsIssued(locked.getId()));
        if (party > left) {
            throw new ApiException(ErrorCode.CONFLICT, left == 0 ? "Sorry, this event is full"
                    : "Sorry, there are only " + left + " places left", Map.of("guests", "too many people"));
        }
        requireTypesAvailable(priced.perType(), Map.of());
        if (priced.passcode() != null && codes.use(priced.passcode().getId()) == 0) {
            throw new ApiException(ErrorCode.CONFLICT, "This passcode has just been used up", Map.of("passcode", "used up"));
        }
        EventRequest r = new EventRequest(locked, host.id(), s.host().fullName().strip(), host.phone(),
                s.host().email().strip(), s.host().gender(), s.note());
        for (Person p : s.guests()) {
            r.addGuest(p.fullName().strip(), p.phone(), p.email(), p.gender(), p.ticketTypeId());
        }
        r.price(s.host().ticketTypeId(), priced.passcode() == null ? null : priced.passcode().getId(), priced.total(), s.ageConfirmed());
        while (requests.existsByCode(r.getCode())) {
            r.regenerateCode();
        }
        requests.saveAndFlush(r);

        if (!locked.isRequiresApproval()) {
            List<Pass> issued = issue(locked, r, null, org, true);
            r.approve(null, now);
            requests.save(r);
            publisher.publishEvent(new RequestMail(r.getId(), RequestMail.Kind.APPROVED));
            return new RequestView(r, issued, List.of(), names(locked.getId()), locked.getCurrency());
        }
        publisher.publishEvent(new RequestMail(r.getId(), RequestMail.Kind.REQUEST_RECEIVED));
        return new RequestView(r, List.of(), List.of(), names(locked.getId()), locked.getCurrency());
    }

    record Priced(BigDecimal total, Map<TicketType, Integer> perType, Passcode passcode) {
    }

    /**
     * Ticket types, passcode and door rules for one submission. On an event with no active types,
     * nobody picks a ticket (free entry, as before ticket types existed).
     */
    Priced price(Event event, Submission s) {
        List<TicketType> all = types.findByEventIdOrderBySortOrderAscCreatedAtAsc(event.getId());
        boolean ticketed = all.stream().anyMatch(TicketType::isActive);
        Passcode code = null;
        if (s.passcode() != null && !s.passcode().isBlank()) {
            code = codes.findByEventIdAndCode(event.getId(), Passcode.normalise(s.passcode())).filter(Passcode::usable)
                    .orElseThrow(() -> new ApiException(ErrorCode.VALIDATION_FAILED, "This passcode isn't valid or has been used up",
                            Map.of("passcode", "not valid")));
        }
        List<Person> people = new ArrayList<>();
        people.add(s.host());
        people.addAll(s.guests());
        Map<TicketType, Integer> perType = new LinkedHashMap<>();
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < people.size(); i++) {
            Person p = people.get(i);
            String field = i == 0 ? "ticketTypeId" : "guests[" + (i - 1) + "].ticketTypeId";
            if (!ticketed) {
                continue;
            }
            if (p.ticketTypeId() == null) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "Choose a ticket for " + p.fullName().strip(), Map.of(field, "choose a ticket"));
            }
            TicketType t = all.stream().filter(x -> x.getId().equals(p.ticketTypeId()) && x.isActive()).findFirst()
                    .orElseThrow(() -> new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of(field, "not a ticket for this event")));
            if (t.isHidden() && (s.passcode() == null || code == null || !code.getTicketTypeId().equals(t.getId()))) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, t.getName() + " needs a passcode", Map.of(field, "needs a passcode"));
            }
            perType.merge(t, 1, Integer::sum);
            total = total.add(t.getPrice());
        }
        for (var e : perType.entrySet()) {
            if (e.getValue() > e.getKey().getMaxPerRequest()) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED,
                        "At most " + e.getKey().getMaxPerRequest() + " " + e.getKey().getName() + " tickets per request",
                        Map.of("guests", "too many " + e.getKey().getName() + " tickets"));
            }
        }
        long men = people.stream().filter(p -> p.gender() == Gender.MALE).count();
        String refusal = event.getGenderRule().refusal(men, people.size() - men);
        if (refusal != null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, refusal, Map.of("guests", refusal));
        }
        if (event.getMinAge() > 0 && !s.ageConfirmed()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Please confirm everyone is " + event.getMinAge() + " or over",
                    Map.of("ageConfirmed", "everyone must be " + event.getMinAge() + "+"));
        }
        return new Priced(total, perType, code);
    }

    /** Own limits of ticket types (on top of the event's places). {@code already}: counted in this transaction. */
    private void requireTypesAvailable(Map<TicketType, Integer> wanted, Map<UUID, Integer> already) {
        for (var e : wanted.entrySet()) {
            TicketType t = e.getKey();
            if (t.getCapacity() == null) {
                continue;
            }
            int left = t.getCapacity() - passes.issuedOfType(t.getId()) - already.getOrDefault(t.getId(), 0);
            if (e.getValue() > left) {
                throw new ApiException(ErrorCode.CONFLICT, left <= 0 ? t.getName() + " is sold out"
                        : "Only " + left + " " + t.getName() + " tickets left", Map.of("guests", t.getName() + " sold out"));
            }
        }
    }

    private Map<UUID, String> names(UUID eventId) {
        Map<UUID, String> out = new HashMap<>();
        types.findByEventIdOrderBySortOrderAscCreatedAtAsc(eventId).forEach(t -> out.put(t.getId(), t.getName()));
        return out;
    }

    // --- staff ---------------------------------------------------------------------------------

    /** Requests waiting for a decision (caller has already checked access to the event). */
    public long pending(UUID eventId) {
        return requests.countByEventIdAndStatus(eventId, EventRequestStatus.PENDING);
    }

    @Transactional(readOnly = true)
    public List<RequestView> forEvent(UUID eventId, EventRequestStatus status) {
        eventService.get(eventId); // organization + venue access
        List<EventRequest> list = status == null ? requests.findByEventIdOrderByCreatedAtAsc(eventId)
                : requests.findByEventIdAndStatusOrderByCreatedAtAsc(eventId, status);
        if (list.isEmpty()) {
            return List.of();
        }
        List<EventNotification> mails = notifications.findByRequestIdInOrderByCreatedAtAsc(list.stream().map(EventRequest::getId).toList());
        Map<UUID, String> names = names(eventId);
        String currency = eventService.get(eventId).getCurrency();
        return list.stream().map(r -> new RequestView(r,
                r.getStatus() == EventRequestStatus.APPROVED ? passes.findByRequestIdOrderByCreatedAtAsc(r.getId()) : List.of(),
                mails.stream().filter(m -> m.getRequestId().equals(r.getId())).toList(), names, currency)).toList();
    }

    @LogExecutionTime("event.approve")
    @Transactional
    public RequestView approve(UUID requestId) {
        EventRequest r = load(requestId);
        if (r.getStatus() != EventRequestStatus.PENDING) {
            throw new ApiException(ErrorCode.INVALID_TRANSITION, "This request was already " + r.getStatus().name().toLowerCase());
        }
        Event visible = eventService.get(r.getEventId());
        if (!visible.isActive()) {
            throw new ApiException(ErrorCode.CONFLICT, "This event is cancelled");
        }
        if (!clock.instant().isBefore(visible.getEndsAt())) {
            throw new ApiException(ErrorCode.CONFLICT, "This event is over");
        }
        Event locked = events.lock(r.getEventId(), r.getOrganizationId()).orElseThrow();
        List<Pass> issued = issue(locked, r, currentUser.principal().userId(), r.getOrganizationId(), false);
        r.approve(currentUser.principal().userId(), clock.instant());
        requests.save(r);
        publisher.publishEvent(new RequestMail(r.getId(), RequestMail.Kind.APPROVED));
        return new RequestView(r, issued, List.of(), names(locked.getId()), locked.getCurrency());
    }

    @Transactional
    public RequestView reject(UUID requestId, String reason) {
        EventRequest r = load(requestId);
        Event e = eventService.get(r.getEventId());
        r.reject(currentUser.principal().userId(), clock.instant(), reason);
        requests.saveAndFlush(r);
        if (r.getPasscodeId() != null) {
            codes.release(r.getPasscodeId()); // a rejected request gives its passcode use back
        }
        eventTables.freeForRequest(r.getId()); // and its tables
        publisher.publishEvent(new RequestMail(r.getId(), RequestMail.Kind.REJECTED));
        return new RequestView(r, List.of(), List.of(), names(e.getId()), e.getCurrency());
    }

    /** Pay at the door (until online payment): staff mark a group paid, or undo it. */
    @Transactional
    public RequestView payment(UUID requestId, boolean paid) {
        EventRequest r = load(requestId);
        Event e = eventService.get(r.getEventId());
        if (paid) {
            r.markPaid(currentUser.principal().userId(), clock.instant());
        } else {
            r.markUnpaid();
        }
        requests.save(r);
        return new RequestView(r, r.getStatus() == EventRequestStatus.APPROVED ? passes.findByRequestIdOrderByCreatedAtAsc(r.getId()) : List.of(),
                List.of(), names(e.getId()), e.getCurrency());
    }

    /** A request of the caller's organization, at a venue the caller works at (checked before anything else is revealed). */
    private EventRequest load(UUID requestId) {
        EventRequest r = requests.findByIdAndOrganizationId(requestId, currentUser.organizationId())
                .orElseThrow(() -> ApiException.notFound("Request", requestId));
        eventService.get(r.getEventId()); // venue access, before its status can show in an error
        return r;
    }

    // --- issuing -------------------------------------------------------------------------------

    /**
     * One pass per person. The host's profile is re-read (a blacklisting since the request counts);
     * friends who gave a phone get a profile too. Caller holds the event row lock.
     */
    private List<Pass> issue(Event event, EventRequest r, UUID actor, UUID org, boolean asService) {
        Map<UUID, TicketType> typeById = new HashMap<>();
        types.findByEventIdOrderBySortOrderAscCreatedAtAsc(event.getId()).forEach(t -> typeById.put(t.getId(), t));
        Map<TicketType, Integer> wanted = new LinkedHashMap<>();
        if (r.getHostTicketTypeId() != null) {
            wanted.merge(typeById.get(r.getHostTicketTypeId()), 1, Integer::sum);
        }
        r.getGuests().stream().filter(g -> g.getTicketTypeId() != null).forEach(g -> wanted.merge(typeById.get(g.getTicketTypeId()), 1, Integer::sum));
        requireTypesAvailable(wanted, Map.of());
        int taken = passes.admitsIssued(event.getId());
        if (taken + r.getPartySize() > event.getCapacity()) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "Only " + Math.max(0, event.getCapacity() - taken) + " places left for this event",
                    Map.of("partySize", "exceeds remaining capacity"));
        }
        GuestClient.Guest host = profile(org, asService,
                new Person(r.getHostName(), r.getHostPhone(), r.getHostEmail(), r.getHostGender()), "phone");
        if (host.blacklisted()) {
            throw new BusinessRuleException(ErrorCode.BR_06, r.getHostName() + " is blacklisted");
        }
        List<Pass> out = new ArrayList<>();
        Set<String> phones = new HashSet<>();
        out.add(Pass.forPerson(event, r, host.id(), r.getHostName(), host.phone(), r.getHostEmail(), r.getHostGender(),
                typeById.get(r.getHostTicketTypeId()), actor));
        phones.add(host.phone());
        for (EventRequestGuest g : r.getGuests()) {
            UUID guestId = null;
            String phone = null;
            if (g.getPhone() != null) {
                GuestClient.Guest p = profile(org, asService, new Person(g.getFullName(), g.getPhone(), g.getEmail(), g.getGender()),
                        "guests[" + (g.getPosition() - 1) + "].phone");
                if (p.blacklisted()) {
                    throw new BusinessRuleException(ErrorCode.BR_06, g.getFullName() + " is blacklisted");
                }
                if (!phones.add(p.phone())) {
                    throw new ApiException(ErrorCode.VALIDATION_FAILED, g.getFullName() + " has the same phone as someone else in the group",
                            Map.of("guests[" + (g.getPosition() - 1) + "].phone", "used twice in this group"));
                }
                guestId = p.id();
                phone = p.phone();
            }
            out.add(Pass.forPerson(event, r, guestId, g.getFullName(), phone, g.getEmail(), g.getGender(),
                    g.getTicketTypeId() == null ? null : typeById.get(g.getTicketTypeId()), actor));
        }
        for (Pass p : out) {
            if (p.getGuestPhone() != null && passes.guestHasLivePass(event.getId(), p.getGuestPhone())) {
                throw new ApiException(ErrorCode.CONFLICT, p.getGuestName() + " already has a pass for this event",
                        Map.of("phone", "already has a pass"));
            }
            while (passes.existsByCode(p.getCode())) {
                p.regenerateCode();
            }
        }
        r.linkHostProfile(host.id(), host.phone());
        return passes.saveAllAndFlush(out);
    }

    /** guest-service find-or-create, as the organization (public page) or as the signed-in staff member. */
    private GuestClient.Guest profile(UUID org, boolean asService, Person p, String field) {
        Supplier<GuestClient.Match> call = () -> guests.findOrCreate(
                new GuestClient.FindOrCreate(org, p.fullName().strip(), p.phone().strip(), p.email() == null || p.email().isBlank() ? null : p.email().strip()));
        try {
            return (asService ? ServiceCallContext.call(org, call) : call.get()).guest();
        } catch (ApiException e) {
            if (e.errorCode() == ErrorCode.BR_12) {
                throw new BusinessRuleException(ErrorCode.BR_12, "Check the phone number for " + p.fullName().strip(),
                        Map.of(field, "not a valid phone number"));
            }
            throw e;
        }
    }
}
