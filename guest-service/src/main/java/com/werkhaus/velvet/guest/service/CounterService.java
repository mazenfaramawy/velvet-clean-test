package com.werkhaus.velvet.guest.service;

import com.werkhaus.velvet.common.audit.AuditActor;
import com.werkhaus.velvet.common.audit.AuditEvent;
import com.werkhaus.velvet.common.audit.Audited;
import com.werkhaus.velvet.common.audit.AuditedResult;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.guest.client.IdentityClient;
import com.werkhaus.velvet.guest.domain.Guest;
import com.werkhaus.velvet.guest.repository.CounterEventRepository;
import com.werkhaus.velvet.guest.repository.GuestRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Visit and no-show counting, driven by reservation outcomes. Each (reservation, kind) counts
 * exactly once, so reservation-service can retry safely.
 * <p>
 * BR-09: when a no-show brings the guest to the organization's threshold (default 3), the guest is
 * blacklisted automatically and the change is audited as a SYSTEM action.
 */
@Service
public class CounterService {

    private static final Logger log = LoggerFactory.getLogger(CounterService.class);

    public enum Kind { VISIT, NO_SHOW }

    public record Outcome(Guest guest, boolean counted, boolean autoBlacklisted) {
    }

    private final GuestRepository guests;
    private final CounterEventRepository events;
    private final IdentityClient identity;
    private final CurrentUser currentUser;
    private final AuditActor actor;
    private final Clock clock;

    public CounterService(GuestRepository guests, CounterEventRepository events, IdentityClient identity,
                          CurrentUser currentUser, AuditActor actor, Clock clock) {
        this.guests = guests;
        this.events = events;
        this.identity = identity;
        this.currentUser = currentUser;
        this.actor = actor;
        this.clock = clock;
    }

    @Audited
    @Transactional
    public AuditedResult<Outcome> record(UUID guestId, UUID reservationId, Kind kind) {
        UUID org = currentUser.organizationId();
        // Remote call first: if identity-service is down we fail (503) before writing anything.
        int threshold = kind == Kind.NO_SHOW ? identity.organization(org).noShowBlacklistThreshold() : Integer.MAX_VALUE;

        Guest guest = guests.lockByIdAndOrganizationId(guestId, org)
                .orElseThrow(() -> ApiException.notFound("Guest", guestId));
        if (events.recordOnce(UUID.randomUUID(), org, guestId, reservationId, kind.name(), clock.instant()) == 0) {
            return AuditedResult.of(new Outcome(guest, false, false));
        }
        List<AuditEvent> audit = new ArrayList<>();
        boolean autoBlacklisted = false;
        if (kind == Kind.VISIT) {
            guest.recordVisit(clock.instant());
        } else {
            guest.recordNoShow();
            if (!guest.isBlacklisted() && guest.getNoShowCount() >= threshold) {
                String reason = "Automatic: " + guest.getNoShowCount() + " no-shows (BR-09, threshold " + threshold + ")";
                guest.blacklist(null, reason, clock.instant());
                autoBlacklisted = true;
                audit.add(actor.systemEvent(org, "Guest", guestId, "ALLOWED", "BLACKLISTED", reason));
                log.atInfo().addKeyValue("brCode", "BR-09").addKeyValue("guestId", guestId)
                        .log("Guest auto-blacklisted after {} no-shows", guest.getNoShowCount());
            }
        }
        return new AuditedResult<>(new Outcome(guest, true, autoBlacklisted), audit);
    }
}
