package com.werkhaus.velvet.reservation.repository;

import com.werkhaus.velvet.reservation.domain.NotificationLogEntry;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationLogRepository extends JpaRepository<NotificationLogEntry, UUID> {

    List<NotificationLogEntry> findByReservationIdOrderByAtAsc(UUID reservationId);
}
