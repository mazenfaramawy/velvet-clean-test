package com.werkhaus.velvet.guest.api;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.CounterRequest;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.CounterResponse;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.FindOrCreateRequest;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.GuestSummary;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.MatchResponse;
import com.werkhaus.velvet.guest.service.CounterService;
import com.werkhaus.velvet.guest.service.GuestService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** For reservation-service only (never routed by the gateway). Scoped to the caller's organization. */
@Hidden
@RestController
@RequestMapping("/internal/guests")
public class InternalGuestController {

    private final GuestService guests;
    private final CounterService counters;
    private final CurrentUser currentUser;

    public InternalGuestController(GuestService guests, CounterService counters, CurrentUser currentUser) {
        this.guests = guests;
        this.counters = counters;
        this.currentUser = currentUser;
    }

    /** BR-12: match a booking to a profile by phone, creating it on first contact. */
    @PostMapping("/find-or-create")
    public MatchResponse findOrCreate(@Valid @RequestBody FindOrCreateRequest b) {
        if (!b.organizationId().equals(currentUser.organizationId())) {
            throw ApiException.forbidden("Organization mismatch");
        }
        var match = guests.findOrCreate(b.organizationId(), b.fullName(), b.phone(), b.email());
        return new MatchResponse(GuestSummary.of(match.guest()), match.created());
    }

    @GetMapping("/{id}")
    public GuestSummary get(@PathVariable UUID id) {
        return GuestSummary.of(guests.get(id));
    }

    /** Count a visit / no-show once per reservation; may auto-blacklist (BR-09). */
    @PostMapping("/{id}/counter-events")
    public CounterResponse count(@PathVariable UUID id, @Valid @RequestBody CounterRequest b) {
        CounterService.Kind kind;
        try {
            kind = CounterService.Kind.valueOf(b.kind());
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of("kind", "must be VISIT or NO_SHOW"));
        }
        var outcome = counters.record(id, b.reservationId(), kind).value();
        return new CounterResponse(GuestSummary.of(outcome.guest()), outcome.counted(), outcome.autoBlacklisted());
    }
}
