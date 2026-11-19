package com.werkhaus.velvet.reservation.service;

import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.reservation.domain.NotificationLogEntry;
import com.werkhaus.velvet.reservation.domain.Reservation;
import com.werkhaus.velvet.reservation.domain.ReservationAuditEntry;
import com.werkhaus.velvet.reservation.domain.ReservationStatus;
import com.werkhaus.velvet.reservation.repository.NotificationLogRepository;
import com.werkhaus.velvet.reservation.repository.ReservationAuditRepository;
import com.werkhaus.velvet.reservation.repository.ReservationRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ReservationQueries {

    private final ReservationRepository reservations;
    private final ReservationAuditRepository audit;
    private final NotificationLogRepository notifications;
    private final ReservationAccess access;
    private final CurrentUser currentUser;

    public ReservationQueries(ReservationRepository reservations, ReservationAuditRepository audit,
                              NotificationLogRepository notifications, ReservationAccess access, CurrentUser currentUser) {
        this.reservations = reservations;
        this.audit = audit;
        this.notifications = notifications;
        this.access = access;
        this.currentUser = currentUser;
    }

    /** The host's list: one venue, one date, optional slot / status / search (name, phone, booking code). */
    public List<Reservation> list(UUID venueId, LocalDate date, UUID slotId, ReservationStatus status, String q) {
        String query = q == null || q.isBlank() ? null : q.trim().replaceFirst("^0+(?=\\d)", "");
        return reservations.search(currentUser.organizationId(), venueId, date, slotId, status, query);
    }

    public Reservation get(UUID id) {
        return access.load(id);
    }

    public List<ReservationAuditEntry> auditTrail(UUID id) {
        access.load(id);
        return audit.findByReservationIdOrderByAtAsc(id);
    }

    public List<NotificationLogEntry> notifications(UUID id) {
        access.load(id);
        return notifications.findByReservationIdOrderByAtAsc(id);
    }

    /** A guest's history across the organization's venues (for the profile page). */
    public Page<Reservation> byGuest(UUID guestId, Pageable pageable) {
        return reservations.findByOrganizationIdAndGuestIdOrderBySlotStartsAtDesc(
                currentUser.organizationId(), guestId, pageable);
    }
}
