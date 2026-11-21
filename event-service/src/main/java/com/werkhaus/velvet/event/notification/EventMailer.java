package com.werkhaus.velvet.event.notification;

import com.werkhaus.velvet.event.domain.Event;
import com.werkhaus.velvet.event.domain.EventNotification;
import com.werkhaus.velvet.event.domain.EventRequest;
import com.werkhaus.velvet.event.domain.EventTable;
import com.werkhaus.velvet.event.domain.Pass;
import com.werkhaus.velvet.event.domain.PaymentStatus;
import com.werkhaus.velvet.event.repository.EventNotificationRepository;
import com.werkhaus.velvet.event.repository.EventRepository;
import com.werkhaus.velvet.event.repository.EventRequestRepository;
import com.werkhaus.velvet.event.repository.EventTableRepository;
import com.werkhaus.velvet.event.repository.PassRepository;
import com.werkhaus.velvet.event.repository.TicketTypeRepository;
import com.werkhaus.velvet.event.service.QrCodes;
import jakarta.mail.internet.MimeMessage;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.HtmlUtils;

/**
 * Guest emails for event requests, sent after the transaction commits and off the request thread
 * (a slow mail server never slows the host or the guest's form). Every attempt is recorded so
 * staff can see whether the guest got it.
 * <ul>
 *   <li>Request received: to the host.</li>
 *   <li>Approved: the host gets every pass in the group (QR + code + link); each friend who gave an
 *       email also gets their own.</li>
 *   <li>Rejected: to the host, with the reason if staff gave one.</li>
 * </ul>
 * QR codes are inline PNG images (Gmail doesn't show SVG); each pass also links to its own page.
 */
@Component
public class EventMailer {

    private static final Logger log = LoggerFactory.getLogger(EventMailer.class);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);

    private final EventRequestRepository requests;
    private final EventRepository events;
    private final PassRepository passes;
    private final EventNotificationRepository notifications;
    private final TicketTypeRepository types;
    private final EventTableRepository tables;
    private final ObjectProvider<JavaMailSender> mail;
    private final boolean enabled;
    private final String from;
    private final String publicBaseUrl;
    private final Clock clock;

    public EventMailer(EventRequestRepository requests, EventRepository events, PassRepository passes,
                       EventNotificationRepository notifications, TicketTypeRepository types, EventTableRepository tables,
                       ObjectProvider<JavaMailSender> mail,
                       @Value("${velvet.notifications.email.enabled:false}") boolean enabled,
                       @Value("${velvet.notifications.email.from:Velvet <no-reply@velvet.test>}") String from,
                       @Value("${velvet.public-base-url:http://localhost:3000}") String publicBaseUrl,
                       Clock clock) {
        this.requests = requests;
        this.events = events;
        this.passes = passes;
        this.notifications = notifications;
        this.types = types;
        this.tables = tables;
        this.mail = mail;
        this.enabled = enabled;
        this.from = from;
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
        this.clock = clock;
    }

    /** One message to one person, with any passes it carries (and their ticket names). */
    record Message(String to, String toName, String subject, String intro, List<Pass> passes, String outro,
                   Map<UUID, String> tickets) {
        Message(String to, String toName, String subject, String intro, List<Pass> passes, String outro) {
            this(to, toName, subject, intro, passes, outro, Map.of());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(RequestMail event) {
        EventRequest r = requests.findWithGuests(event.requestId()).orElse(null);
        if (r == null) {
            return;
        }
        Event e = events.findById(r.getEventId()).orElseThrow();
        for (Message m : compose(event.kind(), r, e)) {
            String status = "SENT";
            String detail = null;
            if (!enabled) {
                status = "SKIPPED";
                detail = "Email is switched off (VELVET_EMAIL_ENABLED)";
            } else {
                try {
                    send(m, e);
                } catch (Exception ex) {
                    status = "FAILED";
                    detail = ex.getMessage();
                    log.atWarn().addKeyValue("requestId", r.getId()).log("Event email failed: {}", ex.toString());
                }
            }
            notifications.save(new EventNotification(r.getOrganizationId(), r.getId(), event.kind().name(), m.to(),
                    m.subject(), status, detail, clock.instant()));
        }
    }

    List<Message> compose(RequestMail.Kind kind, EventRequest r, Event e) {
        String when = when(e);
        String place = e.getVenueName();
        String total = r.getAmountDue().signum() > 0 ? " The total is " + money(r.getAmountDue(), e.getCurrency()) + ", paid at the door." : "";
        return switch (kind) {
            case REQUEST_RECEIVED -> List.of(new Message(r.getHostEmail(), r.getHostName(),
                    e.getName() + ": we received your request",
                    "Thank you for your request for " + people(r.getPartySize()) + " at " + e.getName() + ", " + place + ", "
                            + when + ". We'll email you as soon as it's confirmed." + total,
                    List.of(), "Your request code is " + r.getCode() + "."));
            case REJECTED -> List.of(new Message(r.getHostEmail(), r.getHostName(),
                    e.getName() + ": about your request",
                    "Thank you for your interest in " + e.getName() + ", " + when + ". Unfortunately we can't confirm your request this time."
                            + (r.getDecisionReason() == null ? "" : " " + r.getDecisionReason()),
                    List.of(), "We hope to see you at another event soon."));
            case APPROVED -> approved(r, e, when, place);
        };
    }

    private List<Message> approved(EventRequest r, Event e, String when, String place) {
        List<Pass> group = passes.findByRequestIdOrderByCreatedAtAsc(r.getId());
        Map<UUID, String> tickets = new HashMap<>();
        types.findByEventIdOrderBySortOrderAscCreatedAtAsc(e.getId()).forEach(t -> tickets.put(t.getId(), t.getName()));
        String pay = r.getPaymentStatus() == PaymentStatus.UNPAID
                ? " Please pay " + money(r.getAmountDue(), e.getCurrency()) + " for the group at the door." : "";
        List<String> labels = tables.findByRequestIdOrderByTableLabel(r.getId()).stream().map(EventTable::getTableLabel).toList();
        String table = labels.isEmpty() ? "" : (labels.size() == 1 ? " Your table: " : " Your tables: ") + String.join(", ", labels) + ".";
        List<Message> out = new ArrayList<>();
        out.add(new Message(r.getHostEmail(), r.getHostName(), e.getName() + ": you're on the list",
                "You're confirmed for " + e.getName() + ", " + place + ", " + when + ". "
                        + (group.size() == 1 ? "Here is your pass." : "Here are the passes for all " + group.size()
                        + " of you: everyone has their own, so friends can arrive separately. Forward each one to its owner.") + table + pay,
                group, "Show the QR code (or tell the host the 8-character code) at the door.", tickets));
        for (Pass p : group) {
            boolean ownEmail = p.getGuestEmail() != null && !p.getGuestEmail().isBlank()
                    && !p.getGuestEmail().equalsIgnoreCase(r.getHostEmail());
            if (ownEmail) {
                out.add(new Message(p.getGuestEmail(), p.getGuestName(), e.getName() + ": your pass",
                        r.getHostName() + " added you to their group for " + e.getName() + ", " + place + ", " + when + ". Here is your pass.",
                        List.of(p), "Show the QR code (or tell the host the 8-character code) at the door.", tickets));
            }
        }
        return out;
    }

    private void send(Message m, Event e) throws Exception {
        JavaMailSender sender = mail.getIfAvailable();
        if (sender == null) {
            throw new IllegalStateException("No mail server configured");
        }
        MimeMessage mime = sender.createMimeMessage();
        MimeMessageHelper h = new MimeMessageHelper(mime, true, StandardCharsets.UTF_8.name());
        h.setFrom(from);
        h.setTo(m.to());
        h.setSubject(m.subject());
        h.setText(text(m), html(m, e));
        for (int i = 0; i < m.passes().size(); i++) {
            h.addInline("qr" + i, new ByteArrayResource(QrCodes.png(m.passes().get(i).qrPayload(), 8)), "image/png");
        }
        sender.send(mime);
    }

    String text(Message m) {
        StringBuilder b = new StringBuilder("Hi ").append(m.toName()).append(",\n\n").append(m.intro()).append("\n\n");
        for (Pass p : m.passes()) {
            b.append(p.getGuestName()).append(": ").append(p.getCode()).append("\n  ").append(passLink(p)).append("\n");
        }
        if (!m.passes().isEmpty()) {
            b.append("\n");
        }
        return b.append(m.outro()).append("\n").toString();
    }

    String html(Message m, Event e) {
        StringBuilder b = new StringBuilder()
                .append("<!doctype html><html><body style=\"margin:0;background:#f2f1f4;font-family:-apple-system,Segoe UI,Helvetica,Arial,sans-serif;color:#17141a\">")
                .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:#f2f1f4;padding:24px 12px\"><tr><td align=\"center\">")
                .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"max-width:560px;background:#ffffff;border-radius:16px;overflow:hidden\">")
                .append("<tr><td style=\"background:#5c1229;padding:22px 28px;color:#fbf3f5\">")
                .append("<div style=\"font-family:Archivo,'Helvetica Neue',Arial,sans-serif;font-stretch:expanded;font-weight:700;font-size:22px;letter-spacing:-0.2px\">").append(esc(e.getName())).append("</div>")
                .append("<div style=\"opacity:.8;font-size:14px;margin-top:4px\">").append(esc(e.getVenueName())).append(" · ").append(esc(when(e))).append("</div>")
                .append("</td></tr><tr><td style=\"padding:26px 28px 8px;font-size:16px;line-height:1.5\">")
                .append("<p style=\"margin:0 0 12px\">Hi ").append(esc(m.toName())).append(",</p>")
                .append("<p style=\"margin:0 0 4px\">").append(esc(m.intro())).append("</p></td></tr>");
        for (int i = 0; i < m.passes().size(); i++) {
            Pass p = m.passes().get(i);
            b.append("<tr><td style=\"padding:14px 28px\"><table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"border:1px solid #e2e0e6;border-radius:14px\"><tr>")
                    .append("<td style=\"padding:16px;width:170px\" valign=\"top\"><img src=\"cid:qr").append(i)
                    .append("\" width=\"160\" height=\"160\" alt=\"QR pass\" style=\"display:block;width:160px;height:160px\"></td>")
                    .append("<td style=\"padding:16px 16px 16px 4px\" valign=\"middle\">")
                    .append("<div style=\"font-size:18px;font-weight:600\">").append(esc(p.getGuestName())).append("</div>")
                    .append(m.tickets().containsKey(p.getTicketTypeId()) ? "<div style=\"font-size:13px;color:#5a5560;margin-top:2px\">"
                            + esc(m.tickets().get(p.getTicketTypeId())) + "</div>" : "")
                    .append("<div style=\"font-family:Archivo,'Helvetica Neue',Arial,sans-serif;font-stretch:expanded;font-weight:700;font-size:22px;letter-spacing:2px;margin:8px 0\">").append(esc(p.getCode())).append("</div>")
                    .append("<a href=\"").append(esc(passLink(p))).append("\" style=\"display:inline-block;background:#8a1c3c;color:#ffffff;text-decoration:none;padding:10px 16px;border-radius:10px;font-size:14px;font-weight:600\">Open pass</a>")
                    .append("</td></tr></table></td></tr>");
        }
        return b.append("<tr><td style=\"padding:12px 28px 28px;font-size:14px;color:#5a5560;line-height:1.5\">").append(esc(m.outro())).append("</td></tr>")
                .append("</table></td></tr></table></body></html>").toString();
    }

    String passLink(Pass p) {
        return publicBaseUrl + "/pass/" + p.getToken();
    }

    private static String when(Event e) {
        ZoneId zone = ZoneId.of(e.getTimezone());
        return DAY.format(e.getEventDate()) + ", " + TIME.format(e.getStartsAt().atZone(zone)) + "–" + TIME.format(e.getEndsAt().atZone(zone));
    }

    static String money(BigDecimal amount, String currency) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.ENGLISH);
        f.setMinimumFractionDigits(amount.stripTrailingZeros().scale() > 0 ? 2 : 0);
        f.setMaximumFractionDigits(2);
        return f.format(amount) + " " + currency;
    }

    private static String people(int n) {
        return n == 1 ? "1 person" : n + " people";
    }

    private static String esc(String s) {
        return s == null ? "" : HtmlUtils.htmlEscape(s);
    }
}
