package com.werkhaus.velvet.reservation.notification;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Email via SMTP (local stack: Mailpit at http://localhost:8025). Guests without an email are skipped. */
@Component
@ConditionalOnProperty(name = "velvet.notifications.email.enabled", havingValue = "true")
public class EmailNotificationAdapter implements NotificationPort {

    private final JavaMailSender mail;
    private final String from;

    public EmailNotificationAdapter(JavaMailSender mail, @Value("${velvet.notifications.email.from}") String from) {
        this.mail = mail;
        this.from = from;
    }

    @Override
    public String channel() {
        return "EMAIL";
    }

    @Override
    public boolean canDeliver(Notification n) {
        return n.email() != null && !n.email().isBlank();
    }

    @Override
    public void deliver(Notification n) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(n.email());
        message.setSubject(n.subject());
        message.setText(n.body());
        mail.send(message);
    }
}
