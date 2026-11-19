package com.werkhaus.velvet.event.service;

import com.werkhaus.velvet.common.audit.LogExecutionTime;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.BusinessRuleException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.event.client.GuestClient;
import com.werkhaus.velvet.event.domain.Event;
import com.werkhaus.velvet.event.domain.Pass;
import com.werkhaus.velvet.event.domain.PassStatus;
import com.werkhaus.velvet.event.repository.EventRepository;
import com.werkhaus.velvet.event.repository.PassRepository;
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
    private final EventRepository events;
    private final PassRepository passes;
    private final GuestClient guests;
    private final CurrentUser currentUser;
    private final Clock clock;

    public PassService(EventService eventService, EventRepository events, PassRepository passes, GuestClient guests,
                       CurrentUser currentUser, Clock clock) {
        this.eventService = eventService;
        this.events = events;
        this.passes = passes;
        this.guests = guests;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    public record CheckIn(Pass pass, Event event) {
    }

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
        Pass pass = new Pass(event, guest.id(), guest.fullName(), guest.phone(),
                email == null || email.isBlank() ? guest.email() : email.trim(), admits, currentUser.principal().userId());
        while (passes.existsByCode(pass.getCode())) {
            pass = new Pass(event, guest.id(), guest.fullName(), guest.phone(), pass.getGuestEmail(), admits,
                    currentUser.principal().userId());
        }
        return passes.saveAndFlush(pass);
    }

    @Transactional
    public Pass revoke(UUID passId) {
        Pass pass = load(passId);
        pass.revoke(clock.instant());
        return passes.save(pass);
    }

    @Transactional(readOnly = true)
    public Pass load(UUID passId) {
        Pass pass = passes.findByIdAndOrganizationId(passId, org()).orElseThrow(() -> ApiException.notFound("Pass", passId));
        eventService.get(pass.getEventId()); // venue access
        return pass;
    }

    /**
     * BR-11: a pass admits once, and only on its event's date. The QR payload or the typed code
     * identifies it; the conditional UPDATE decides the winner if it is scanned twice at once.
     */
    @LogExecutionTime("pass.checkIn")
    @Transactional // a refusal writes nothing, so rolling back on it is correct
    public CheckIn checkIn(String scanned) {
        Instant now = clock.instant();
        Pass pass = find(scanned);
        Event event = eventService.get(pass.getEventId());
        ZoneId zone = ZoneId.of(event.getTimezone());
        if (!event.isActive()) {
            throw new BusinessRuleException(ErrorCode.BR_11, "This event was cancelled", Map.of("event", event.getName()));
        }
        if (pass.getStatus() == PassStatus.REVOKED) {
            throw new BusinessRuleException(ErrorCode.BR_11, "This pass was revoked", Map.of("guest", pass.getGuestName()));
        }
        if (pass.getStatus() == PassStatus.CHECKED_IN) {
            throw alreadyUsed(pass, zone);
        }
        if (!event.admitsOn(now)) {
            throw new BusinessRuleException(ErrorCode.BR_11,
                    "This pass is for " + DAY.format(event.getEventDate()) + ", not today",
                    Map.of("eventDate", event.getEventDate().toString()));
        }
        if (passes.checkInOnce(pass.getId(), now, currentUser.principal().userId()) == 0) {
            throw alreadyUsed(passes.findById(pass.getId()).orElseThrow(), zone); // lost the race
        }
        return new CheckIn(passes.findById(pass.getId()).orElseThrow(), event);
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

    private static BusinessRuleException alreadyUsed(Pass pass, ZoneId zone) {
        String at = pass.getCheckedInAt() == null ? "" : " at " + TIME.format(pass.getCheckedInAt().atZone(zone));
        return new BusinessRuleException(ErrorCode.BR_11, "Already used" + at, Map.of("guest", pass.getGuestName()));
    }

    private static ApiException unknown() {
        return new ApiException(ErrorCode.NOT_FOUND, "No pass matches this code", Map.of("code", "not found"));
    }

    private UUID org() {
        return currentUser.organizationId();
    }
}
