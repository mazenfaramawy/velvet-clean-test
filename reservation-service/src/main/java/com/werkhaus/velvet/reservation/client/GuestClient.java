package com.werkhaus.velvet.reservation.client;

import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/** guest-service by Eureka name. */
@FeignClient(name = "guest-service", contextId = "reservationGuestClient", path = "/internal/guests", primary = false)
public interface GuestClient {

    /** BR-12: phone normalized by guest-service; one profile per phone per organization. */
    @PostMapping("/find-or-create")
    Match findOrCreate(@RequestBody FindOrCreate request);

    @GetMapping("/{id}")
    Guest get(@PathVariable("id") UUID id);

    /** Idempotent per (reservation, kind); a NO_SHOW may auto-blacklist (BR-09). */
    @PostMapping("/{id}/counter-events")
    Counted count(@PathVariable("id") UUID guestId, @RequestBody CounterEvent event);

    record FindOrCreate(UUID organizationId, String fullName, String phone, String email) {
    }

    record Guest(UUID id, String fullName, String phone, String email, boolean blacklisted, boolean highCaliber,
                 String categoryName, int visitCount, int noShowCount) {
    }

    record Match(Guest guest, boolean created) {
    }

    record CounterEvent(UUID reservationId, String kind) {
    }

    record Counted(Guest guest, boolean counted, boolean autoBlacklisted) {
    }
}
