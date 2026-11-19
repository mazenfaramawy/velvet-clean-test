package com.werkhaus.velvet.reservation.repository;

import com.werkhaus.velvet.reservation.domain.Reservation;
import com.werkhaus.velvet.reservation.domain.ReservationStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {

    Optional<Reservation> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<Reservation> findByBookingCode(String bookingCode);

    boolean existsByBookingCode(String bookingCode);

    /** BR-13 pre-check (the partial unique index is the real guarantee). */
    @Query("""
            select count(r) > 0 from Reservation r
            where r.venueId = :venue and r.slotId = :slot and r.serviceDate = :date and r.guestPhone = :phone
              and r.status in :statuses
            """)
    boolean phoneHasActive(@Param("venue") UUID venueId, @Param("slot") UUID slotId, @Param("date") LocalDate date,
                           @Param("phone") String phone, @Param("statuses") Collection<ReservationStatus> statuses);

    /** Tables held in a slot (BR-03), optionally ignoring one reservation (re-assigning its table). */
    @Query("""
            select r.tableId from Reservation r
            where r.venueId = :venue and r.slotId = :slot and r.serviceDate = :date and r.tableId is not null
              and r.status in :statuses and (:except is null or r.id <> :except)
            """)
    List<UUID> heldTables(@Param("venue") UUID venueId, @Param("slot") UUID slotId, @Param("date") LocalDate date,
                          @Param("statuses") Collection<ReservationStatus> statuses, @Param("except") UUID except);

    @Query("""
            select r from Reservation r
            where r.organizationId = :org and r.venueId = :venue and r.serviceDate = :date
              and (:slot is null or r.slotId = :slot)
              and (:status is null or r.status = :status)
              and (:q is null
                   or lower(r.guestName) like lower(concat('%', cast(:q as string), '%'))
                   or r.guestPhone like concat('%', cast(:q as string), '%')
                   or r.bookingCode = upper(cast(:q as string)))
            order by r.arrivalAt, r.guestName
            """)
    List<Reservation> search(@Param("org") UUID organizationId, @Param("venue") UUID venueId,
                             @Param("date") LocalDate date, @Param("slot") UUID slotId,
                             @Param("status") ReservationStatus status, @Param("q") String query);

    /** Every request still waiting for a decision whose slot hasn't ended yet, on any date. */
    @Query("""
            select r from Reservation r
            where r.organizationId = :org and r.venueId = :venue
              and r.status = com.werkhaus.velvet.reservation.domain.ReservationStatus.REQUESTED
              and r.slotEndsAt > :now
            order by r.slotStartsAt, r.createdAt
            """)
    List<Reservation> pendingRequests(@Param("org") UUID organizationId, @Param("venue") UUID venueId, @Param("now") Instant now);

    /** Find a booking whatever its date: name, phone or booking code. Most recent first. */
    @Query("""
            select r from Reservation r
            where r.organizationId = :org and r.venueId = :venue
              and (lower(r.guestName) like lower(concat('%', cast(:q as string), '%'))
                   or r.guestPhone like concat('%', cast(:q as string), '%')
                   or r.bookingCode = upper(cast(:q as string)))
            order by r.slotStartsAt desc
            """)
    List<Reservation> searchAllDates(@Param("org") UUID organizationId, @Param("venue") UUID venueId,
                                     @Param("q") String query, Pageable pageable);

    List<Reservation> findByOrganizationIdAndVenueIdAndServiceDateAndSlotId(UUID organizationId, UUID venueId,
                                                                           LocalDate date, UUID slotId);

    Page<Reservation> findByOrganizationIdAndGuestIdOrderBySlotStartsAtDesc(UUID organizationId, UUID guestId, Pageable pageable);

    /** Confirmed reservations whose slot starts within the reminder window and haven't been reminded. */
    @Query("""
            select r.id from Reservation r
            where r.status = com.werkhaus.velvet.reservation.domain.ReservationStatus.CONFIRMED
              and r.reminderSentAt is null and r.slotStartsAt > :from and r.slotStartsAt <= :to
            """)
    List<UUID> dueForReminder(@Param("from") Instant from, @Param("to") Instant to);

    /** Claims the reminder exactly once, even with several instances running. */
    @Modifying
    @Query("update Reservation r set r.reminderSentAt = :now where r.id = :id and r.reminderSentAt is null")
    int claimReminder(@Param("id") UUID id, @Param("now") Instant now);
}
