package com.werkhaus.velvet.reservation.domain;

import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A message an ADMIN writes once and agents pick from a list (agents never type free text to guests).
 * Placeholders: {{guestName}} {{venueName}} {{date}} {{time}} {{slotName}} {{partySize}} {{bookingCode}}.
 */
@Entity
@Table(name = "message_template")
public class MessageTemplate extends BaseEntity {

    public static final String KIND_CANCELLATION = "CANCELLATION";
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*(\\w+)\\s*}}");

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    /** Null = available at every venue of the organization. */
    @Column(name = "venue_id")
    private UUID venueId;

    @Column(nullable = false, length = 16)
    private String kind = KIND_CANCELLATION;

    @Column(nullable = false, length = 80)
    private String title;

    @Column(nullable = false, length = 150)
    private String subject;

    @Column(nullable = false, length = 4000)
    private String body;

    @Column(nullable = false)
    private boolean active = true;

    protected MessageTemplate() {
    }

    public MessageTemplate(UUID organizationId, UUID venueId, String title, String subject, String body) {
        this.organizationId = organizationId;
        this.venueId = venueId;
        this.title = title;
        this.subject = subject;
        this.body = body;
    }

    public MessageTemplate withFixedId(UUID id) {
        assignId(id);
        return this;
    }

    public void update(String title, String subject, String body, Boolean active) {
        if (title != null) {
            this.title = title;
        }
        if (subject != null) {
            this.subject = subject;
        }
        if (body != null) {
            this.body = body;
        }
        if (active != null) {
            this.active = active;
        }
    }

    public boolean appliesTo(UUID venueId) {
        return active && (this.venueId == null || this.venueId.equals(venueId));
    }

    /** Unknown placeholders are left as typed, so a typo is visible in the preview instead of vanishing. */
    public static String render(String text, Map<String, String> values) {
        Matcher m = PLACEHOLDER.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String value = values.get(m.group(1));
            m.appendReplacement(out, Matcher.quoteReplacement(value != null ? value : m.group(0)));
        }
        m.appendTail(out);
        return out.toString();
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getVenueId() {
        return venueId;
    }

    public String getKind() {
        return kind;
    }

    public String getTitle() {
        return title;
    }

    public String getSubject() {
        return subject;
    }

    public String getBody() {
        return body;
    }

    public boolean isActive() {
        return active;
    }
}
