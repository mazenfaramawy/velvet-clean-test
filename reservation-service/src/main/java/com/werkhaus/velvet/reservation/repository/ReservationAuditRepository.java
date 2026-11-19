package com.werkhaus.velvet.reservation.repository;

import com.werkhaus.velvet.reservation.domain.ReservationAuditEntry;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservationAuditRepository extends JpaRepository<ReservationAuditEntry, UUID> {

    List<ReservationAuditEntry> findByReservationIdOrderByAtAsc(UUID reservationId);
}
