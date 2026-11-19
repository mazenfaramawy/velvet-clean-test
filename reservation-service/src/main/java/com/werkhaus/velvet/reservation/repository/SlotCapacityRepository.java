package com.werkhaus.velvet.reservation.repository;

import com.werkhaus.velvet.reservation.domain.SlotCapacity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SlotCapacityRepository extends JpaRepository<SlotCapacity, SlotCapacity.Key> {

    /** Creates the counter row on first use; concurrent first bookings don't collide. */
    @Modifying
    @Query(value = """
            insert into slot_capacity (venue_id, slot_id, service_date, organization_id, capacity,
                                       covers_pending, covers_confirmed, covers_seated, updated_at)
            values (:venue, :slot, :date, :org, :capacity, 0, 0, 0, :now)
            on conflict (venue_id, slot_id, service_date) do nothing
            """, nativeQuery = true)
    int createIfAbsent(@Param("venue") UUID venueId, @Param("slot") UUID slotId, @Param("date") LocalDate date,
                       @Param("org") UUID organizationId, @Param("capacity") int capacity, @Param("now") Instant now);

    /** SELECT … FOR UPDATE: every change of covers in a slot is serialized on this row (BR-02). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from SlotCapacity c where c.venueId = :venue and c.slotId = :slot and c.serviceDate = :date")
    Optional<SlotCapacity> lock(@Param("venue") UUID venueId, @Param("slot") UUID slotId, @Param("date") LocalDate date);

    List<SlotCapacity> findByVenueIdAndServiceDate(UUID venueId, LocalDate date);
}
