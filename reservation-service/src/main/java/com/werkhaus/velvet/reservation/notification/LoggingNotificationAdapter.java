package com.werkhaus.velvet.reservation.notification;

import com.werkhaus.velvet.common.security.PhoneMask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Always on: a structured log line per notification (phone masked). */
@Component
public class LoggingNotificationAdapter implements NotificationPort {

    private static final Logger log = LoggerFactory.getLogger("velvet.notifications");

    @Override
    public String channel() {
        return "LOG";
    }

    @Override
    public boolean canDeliver(Notification n) {
        return true;
    }

    @Override
    public void deliver(Notification n) {
        log.atInfo()
                .addKeyValue("kind", n.kind())
                .addKeyValue("reservationId", n.reservationId())
                .addKeyValue("phone", PhoneMask.mask(n.phone()))
                .log("Notify guest: {}", n.subject());
    }
}
