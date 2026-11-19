package com.werkhaus.velvet.event.client;

import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/** guest-service: one profile per phone per organization (BR-12), shared with reservations. */
@FeignClient(name = "guest-service", contextId = "eventGuestClient", path = "/internal/guests", primary = false)
public interface GuestClient {

    @PostMapping("/find-or-create")
    Match findOrCreate(@RequestBody FindOrCreate request);

    record FindOrCreate(UUID organizationId, String fullName, String phone, String email) {
    }

    record Guest(UUID id, String fullName, String phone, String email, boolean blacklisted) {
    }

    record Match(Guest guest, boolean created) {
    }
}
