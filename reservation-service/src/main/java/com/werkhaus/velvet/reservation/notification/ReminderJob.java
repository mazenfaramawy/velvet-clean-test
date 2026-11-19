package com.werkhaus.velvet.reservation.notification;

import com.werkhaus.velvet.reservation.repository.ReservationRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reminds confirmed guests a few hours before their slot. Each reminder is claimed with a
 * conditional UPDATE, so it is sent once even if several instances run this job.
 */
@Component
public class ReminderJob {

    private final ReservationRepository reservations;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final Duration leadTime;

    public ReminderJob(ReservationRepository reservations, ApplicationEventPublisher events, Clock clock,
                       @Value("${velvet.notifications.reminder-lead-time:PT3H}") Duration leadTime) {
        this.reservations = reservations;
        this.events = events;
        this.clock = clock;
        this.leadTime = leadTime;
    }

    @Scheduled(fixedDelayString = "${velvet.notifications.reminder-interval:PT5M}", initialDelayString = "PT1M")
    @Transactional
    public void sendDueReminders() {
        Instant now = clock.instant();
        for (UUID id : reservations.dueForReminder(now, now.plus(leadTime))) {
            if (reservations.claimReminder(id, now) == 1) {
                events.publishEvent(ReservationEvent.of(ReservationEvent.Kind.REMINDER, id));
            }
        }
    }
}
