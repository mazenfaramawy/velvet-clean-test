package com.werkhaus.velvet.reservation.notification;

/**
 * A way to reach a guest. v1 ships a logging adapter and an email adapter; WhatsApp and SMS
 * adapters will implement this same interface (they receive the phone in E.164) without any
 * change to the booking code.
 */
public interface NotificationPort {

    /** Channel name stored in notification_log, e.g. "LOG", "EMAIL", "WHATSAPP", "SMS". */
    String channel();

    /** Whether this channel can reach this guest (e.g. email needs an address). */
    boolean canDeliver(Notification notification);

    /** @throws RuntimeException on failure; the dispatcher logs it and carries on with other channels. */
    void deliver(Notification notification);
}
