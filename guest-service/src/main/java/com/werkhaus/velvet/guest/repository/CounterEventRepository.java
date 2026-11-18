package com.werkhaus.velvet.guest.repository;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Idempotency ledger for visit / no-show counting: one row per (reservation, kind). */
public interface CounterEventRepository extends Repository<com.werkhaus.velvet.guest.domain.Guest, UUID> {

    /** @return 1 if this (reservation, kind) is new, 0 if it was already counted (a retry). */
    @Modifying
    @Query(value = """
            insert into guest_counter_event (id, organization_id, guest_id, reservation_id, kind, created_at)
            values (:id, :org, :guest, :reservation, :kind, :now)
            on conflict (reservation_id, kind) do nothing
            """, nativeQuery = true)
    int recordOnce(@Param("id") UUID id, @Param("org") UUID organizationId, @Param("guest") UUID guestId,
                   @Param("reservation") UUID reservationId, @Param("kind") String kind, @Param("now") Instant now);
}
