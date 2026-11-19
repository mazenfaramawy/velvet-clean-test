package com.werkhaus.velvet.reservation.notification;

import com.werkhaus.velvet.reservation.domain.NotificationLogEntry;
import com.werkhaus.velvet.reservation.domain.Reservation;
import com.werkhaus.velvet.reservation.repository.NotificationLogRepository;
import com.werkhaus.velvet.reservation.repository.ReservationRepository;
import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends guest notifications after the booking transaction commits (never for a rolled-back change),
 * asynchronously so a slow mail server never slows down a host. Texts come from message bundles
 * (i18n-ready); venue cancellations use the admin's template. Every attempt is logged.
 */
@Component
public class NotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(NotificationDispatcher.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);

    private final ReservationRepository reservations;
    private final NotificationLogRepository logRepository;
    private final List<NotificationPort> ports;
    private final MessageSource messages;
    private final Clock clock;

    public NotificationDispatcher(ReservationRepository reservations, NotificationLogRepository logRepository,
                                  List<NotificationPort> ports, MessageSource messages, Clock clock) {
        this.reservations = reservations;
        this.logRepository = logRepository;
        this.ports = ports;
        this.messages = messages;
        this.clock = clock;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(ReservationEvent event) {
        Reservation r = reservations.findById(event.reservationId()).orElse(null);
        if (r == null) {
            return;
        }
        Notification n = compose(event, r);
        for (NotificationPort port : ports) {
            if (!port.canDeliver(n)) {
                continue;
            }
            String status = "SENT";
            String detail = null;
            try {
                port.deliver(n);
            } catch (RuntimeException e) {
                status = "FAILED";
                detail = e.getMessage();
                log.atWarn().addKeyValue("channel", port.channel()).addKeyValue("reservationId", r.getId())
                        .log("Notification failed: {}", e.toString());
            }
            if (!"LOG".equals(port.channel())) {
                logRepository.save(new NotificationLogEntry(r.getOrganizationId(), r.getId(), event.kind().name(),
                        port.channel(), n.email(), n.subject(), status, detail, clock.instant()));
            }
        }
    }

    Notification compose(ReservationEvent event, Reservation r) {
        if (event.subject() != null) {
            return new Notification(r.getOrganizationId(), r.getId(), event.kind(), r.getGuestName(), r.getGuestPhone(),
                    r.getGuestEmail(), event.subject(), event.body());
        }
        ZoneId zone = ZoneId.of("Africa/Cairo");
        Object[] args = {r.getGuestName(), r.getVenueName(), DATE.format(r.getServiceDate()),
                TIME.format(r.getArrivalAt().atZone(zone)), r.getPartySize(), r.getBookingCode(),
                r.getTableLabel() == null ? "" : r.getTableLabel()};
        String key = "notification." + event.kind().name();
        Locale locale = Locale.ENGLISH;
        return new Notification(r.getOrganizationId(), r.getId(), event.kind(), r.getGuestName(), r.getGuestPhone(),
                r.getGuestEmail(), messages.getMessage(key + ".subject", args, locale),
                messages.getMessage(key + ".body", args, locale));
    }
}
