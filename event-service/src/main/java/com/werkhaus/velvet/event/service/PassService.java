package com.werkhaus.velvet.event.service;

import com.werkhaus.velvet.common.audit.LogExecutionTime;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.BusinessRuleException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.event.client.GuestClient;
import com.werkhaus.velvet.event.domain.Event;
import com.werkhaus.velvet.event.domain.EventRequest;
import com.werkhaus.velvet.event.domain.EventTable;
import com.werkhaus.velvet.event.domain.TicketType;
import com.werkhaus.velvet.event.domain.Gender;
import com.werkhaus.velvet.event.domain.Pass;
import com.werkhaus.velvet.event.domain.PassStatus;
import com.werkhaus.velvet.event.repository.EventRepository;
import com.werkhaus.velvet.event.repository.EventRequestRepository;
import com.werkhaus.velvet.event.repository.EventTableRepository;
import com.werkhaus.velvet.event.repository.PassRepository;
import com.werkhaus.velvet.event.repository.TicketTypeRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Issuing, revoking and scanning passes. */
@Service
public class PassService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH);

    private final EventService eventService;
    private final EventTableRepository eventTables;
    private final EventRepository events;
    private final PassRepository passes;
    private final GuestClient guests;
    private final CurrentUser currentUser;
    private final Clock clock;
    private final TicketTypeRepository types;
    private final EventRequestRepository requests;

    public PassService(EventService eventService, EventRepository events, PassRepository passes, GuestClient guests,
                       CurrentUser currentUser, Clock clock, TicketTypeRepository types, EventRequestRepository requests,
                       EventTableRepository eventTables) {
        this.eventTables = eventTables;
        this.types = types;
        this.requests = requests;
        this.eventService = eventService;
        this.events = events;
        this.passes = passes;
        this.guests = guests;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    public record CheckIn(Pass pass, Event event) {
    }

    /**
     * What the door sees after a scan: the pass, its event, whether people may come in now, its
     * ticket type and (for passes from a request) the group's payment, so unpaid groups pay first.
     */
    /** {@code tables}: labels of the tables the guest's group has tonight, so the door can point them there. */
    public record DoorCheck(Pass pass, Event event, DoorState state, String message, String ticketName, EventRequest request,
                            List<String> tables) {
        DoorCheck(Pass pass, Event event, DoorState state, String message) {
            this(pass, event, state, message, null, null, List.of());
        }
    }

    public enum DoorState { OK, USED, REVOKED, CANCELLED, NOT_TODAY }

    @Transactional(readOnly = true)
    public List<Pass> forEvent(UUID eventId) {
        return passes.findByEventIdOrderByGuestNameAsc(eventService.get(eventId).getId());
    }

    /**
     * Guest profile first (remote, BR-12), then in one transaction: lock the event, check capacity
     * and the one-live-pass-per-guest rule, save.
     */
    @Transactional
    public Pass issue(UUID eventId, String fullName, String phone, String email, int admits) {
        return issue(eventId, fullName, phone, email, admits, null);
    }

    /** By hand, optionally on a ticket type (usually a free one: FOC). A paid type counts as paid at issue. */
    @Transactional
    public Pass issue(UUID eventId, String fullName, String phone, String email, int admits, UUID ticketTypeId) {
        Event visible = eventService.get(eventId);
        if (!visible.isActive()) {
            throw new ApiException(ErrorCode.CONFLICT, "This event is cancelled");
        }
        GuestClient.Guest guest = guests.findOrCreate(new GuestClient.FindOrCreate(org(), fullName, phone, email)).guest();
        if (guest.blacklisted()) {
            throw new BusinessRuleException(ErrorCode.BR_06, "This guest is blacklisted");
        }
        Event event = events.lock(eventId, org()).orElseThrow();
        int issued = passes.admitsIssued(eventId);
        if (issued + admits > event.getCapacity()) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "Only " + Math.max(0, event.getCapacity() - issued) + " places left for this event",
                    Map.of("admits", "exceeds remaining capacity"));
        }
        if (passes.guestHasLivePass(eventId, guest.phone())) {
            throw new ApiException(ErrorCode.CONFLICT, "This guest already has a pass for this event",
                    Map.of("phone", "already has a pass"));
        }
        TicketType ticket = null;
        if (ticketTypeId != null) {
            ticket = types.findById(ticketTypeId).filter(t -> t.getEventId().equals(eventId) && t.isActive())
                    .orElseThrow(() -> new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of("ticketTypeId", "not a ticket of this event")));
            if (ticket.getCapacity() != null && passes.issuedOfType(ticket.getId()) + admits > ticket.getCapacity()) {
                throw new ApiException(ErrorCode.CONFLICT, ticket.getName() + " is sold out", Map.of("ticketTypeId", "sold out"));
            }
        }
        Pass pass = new Pass(event, guest.id(), guest.fullName(), guest.phone(),
                email == null || email.isBlank() ? guest.email() : email.trim(), admits, currentUser.principal().userId()).ticket(ticket);
        while (passes.existsByCode(pass.getCode())) {
            pass.regenerateCode();
        }
        return passes.saveAndFlush(pass);
    }

    @Transactional
    public Pass revoke(UUID passId) {
        Pass pass = load(passId);
        pass.revoke(clock.instant());
        eventTables.freeForPass(pass.getId()); // a hand-issued pass's table is free again
        return passes.save(pass);
    }

    @Transactional(readOnly = true)
    public Pass load(UUID passId) {
        Pass pass = passes.findByIdAndOrganizationId(passId, org()).orElseThrow(() -> ApiException.notFound("Pass", passId));
        eventService.get(pass.getEventId()); // venue access
        return pass;
    }

    /**
     * The door, step 1: who is this and can they come in? Refusals are part of the answer (not an
     * error) so the screen can show the guest's name next to the reason. Unknown codes are 404.
     */
    @Transactional(readOnly = true)
    public DoorCheck lookup(String scanned) {
        Pass pass = find(scanned);
        Event event = eventService.get(pass.getEventId());
        return check(pass, event, clock.instant());
    }

    /**
     * The door, step 2 (BR-11): admit {@code men + women} people on this pass, on its event's date,
     * never more than it has left. Part of a group can come in now and the rest later.
     */
    @LogExecutionTime("pass.admit")
    @Transactional
    public DoorCheck admit(UUID passId, int men, int women) {
        int n = men + women;
        if (men < 0 || women < 0 || n < 1) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of("men", "admit at least one person"));
        }
        Instant now = clock.instant();
        Pass pass = load(passId);
        Event event = eventService.get(pass.getEventId());
        DoorCheck before = check(pass, event, now);
        if (before.state() != DoorState.OK) {
            throw new BusinessRuleException(ErrorCode.BR_11, before.message(), Map.of("guest", pass.getGuestName()));
        }
        if (n > pass.remaining()) {
            throw new BusinessRuleException(ErrorCode.BR_11,
                    "This pass has " + pass.remaining() + " of " + pass.getAdmits() + " left",
                    Map.of("count", "at most " + pass.remaining()));
        }
        if (passes.admit(pass.getId(), n, men, women, now, currentUser.principal().userId()) == 0) {
            Pass now2 = passes.findById(pass.getId()).orElseThrow(); // lost a race with another scan
            throw new BusinessRuleException(ErrorCode.BR_11,
                    now2.remaining() == 0 ? usedMessage(now2, ZoneId.of(event.getTimezone()))
                            : "Only " + now2.remaining() + " left on this pass", Map.of("guest", pass.getGuestName()));
        }
        return check(passes.findById(pass.getId()).orElseThrow(), event, now);
    }

    /**
     * One-step scan (kept for scanners and the API): admits everyone the pass has left. A one-person
     * pass with a known gender counts that person; otherwise the split stays unknown.
     */
    @LogExecutionTime("pass.checkIn")
    @Transactional
    public CheckIn checkIn(String scanned) {
        Pass pass = find(scanned);
        Event event = eventService.get(pass.getEventId());
        DoorCheck check = check(pass, event, clock.instant());
        if (check.state() != DoorState.OK) {
            throw new BusinessRuleException(ErrorCode.BR_11, check.message(), Map.of("guest", pass.getGuestName()));
        }
        int n = pass.remaining();
        int men = pass.getGender() == Gender.MALE ? n : 0;
        int women = pass.getGender() == Gender.FEMALE ? n : 0;
        if (passes.admit(pass.getId(), n, men, women, clock.instant(), currentUser.principal().userId()) == 0) {
            throw new BusinessRuleException(ErrorCode.BR_11, usedMessage(passes.findById(pass.getId()).orElseThrow(),
                    ZoneId.of(event.getTimezone())), Map.of("guest", pass.getGuestName()));
        }
        return new CheckIn(passes.findById(pass.getId()).orElseThrow(), event);
    }

    /** The guest's own pass page (no login): the 256-bit token in the link is the key. */
    @Transactional(readOnly = true)
    public CheckIn publicPass(String token) {
        Pass pass = passes.findByToken(token == null ? "" : token).orElseThrow(() -> ApiException.notFound("Pass", token));
        Event event = events.findById(pass.getEventId()).orElseThrow();
        return new CheckIn(pass, event);
    }

    private DoorCheck check(Pass pass, Event event, Instant now) {
        DoorCheck c = state(pass, event, now);
        String ticket = pass.getTicketTypeId() == null ? null : types.findById(pass.getTicketTypeId()).map(TicketType::getName).orElse(null);
        EventRequest request = pass.getRequestId() == null ? null : requests.findById(pass.getRequestId()).orElse(null);
        List<String> tableLabels = (pass.getRequestId() != null ? eventTables.findByRequestIdOrderByTableLabel(pass.getRequestId())
                : eventTables.findByPassIdOrderByTableLabel(pass.getId())).stream().map(EventTable::getTableLabel).toList();
        return new DoorCheck(c.pass(), c.event(), c.state(), c.message(), ticket, request, tableLabels);
    }

    private DoorCheck state(Pass pass, Event event, Instant now) {
        ZoneId zone = ZoneId.of(event.getTimezone());
        if (!event.isActive()) {
            return new DoorCheck(pass, event, DoorState.CANCELLED, "This event was cancelled");
        }
        if (pass.getStatus() == PassStatus.REVOKED) {
            return new DoorCheck(pass, event, DoorState.REVOKED, "This pass was revoked");
        }
        if (pass.getStatus() == PassStatus.CHECKED_IN) {
            return new DoorCheck(pass, event, DoorState.USED, usedMessage(pass, zone));
        }
        if (!event.admitsOn(now)) {
            return new DoorCheck(pass, event, DoorState.NOT_TODAY, "This pass is for " + DAY.format(event.getEventDate()) + ", not today");
        }
        return new DoorCheck(pass, event, DoorState.OK, null);
    }

    private static String usedMessage(Pass pass, ZoneId zone) {
        String at = pass.getCheckedInAt() == null ? "" : " (first in at " + TIME.format(pass.getCheckedInAt().atZone(zone)) + ")";
        return pass.getAdmits() == 1 ? "Already used" + at : "Everyone on this pass is already in" + at;
    }

    private Pass find(String scanned) {
        String value = scanned == null ? "" : scanned.trim();
        if (value.startsWith(Pass.QR_PREFIX)) {
            return passes.findByTokenAndOrganizationId(value.substring(Pass.QR_PREFIX.length()), org())
                    .orElseThrow(PassService::unknown);
        }
        String code = value.toUpperCase(Locale.ROOT).replace('O', '0').replace('I', '1').replace('L', '1').replaceAll("[\\s-]", "");
        return passes.findByCodeAndOrganizationId(code, org()).orElseThrow(PassService::unknown);
    }

    private static ApiException unknown() {
        return new ApiException(ErrorCode.NOT_FOUND, "No pass matches this code", Map.of("code", "not found"));
    }

    private UUID org() {
        return currentUser.organizationId();
    }
}
