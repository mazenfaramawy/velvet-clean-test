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
    private final java.time.Clock clock;

    public ReservationQueries(ReservationRepository reservations, ReservationAuditRepository audit,
                              NotificationLogRepository notifications, ReservationAccess access, CurrentUser currentUser,
                              java.time.Clock clock) {
        this.reservations = reservations;
        this.audit = audit;
        this.notifications = notifications;
        this.access = access;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    /** The host's list: one venue, one date, optional slot / status / search (name, phone, booking code). */
    public List<Reservation> list(UUID venueId, LocalDate date, UUID slotId, ReservationStatus status, String q) {
        String query = q == null || q.isBlank() ? null : normalizeQuery(q);
        return reservations.search(currentUser.organizationId(), venueId, date, slotId, status, query);
    }

    /** Requests waiting for approval at a venue, for every date from now on (oldest slot first). */
    public List<Reservation> pendingRequests(UUID venueId) {
        return reservations.pendingRequests(currentUser.organizationId(), venueId, java.time.Instant.now(clock));
    }

    /** Name, phone or booking code across all dates (up to 50, most recent first). */
    public List<Reservation> searchAllDates(UUID venueId, String q) {
        String query = normalizeQuery(q);
        if (query.length() < 2) {
            return List.of();
        }
        return reservations.searchAllDates(currentUser.organizationId(), venueId, query,
                org.springframework.data.domain.PageRequest.of(0, 50));
    }

    /**
     * "0111 225 5411", "+20 111…" → "1112255411", which is contained in the stored +201112255411.
     * Anything that isn't phone-like (a name, a booking code) is only trimmed.
     */
    static String normalizeQuery(String q) {
        String trimmed = q.trim();
        String compact = trimmed.replaceAll("[\\s()+\\-]", "");
        return compact.matches("\\d{3,}") ? compact.replaceFirst("^0+", "") : trimmed;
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
