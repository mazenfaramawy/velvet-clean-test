package com.werkhaus.velvet.reservation.service;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.reservation.domain.MessageTemplate;
import com.werkhaus.velvet.reservation.domain.Reservation;
import com.werkhaus.velvet.reservation.repository.MessageTemplateRepository;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cancellation messages: ADMIN writes them, agents pick one. */
@Service
public class TemplateService {

    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH);
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);

    private final MessageTemplateRepository templates;
    private final CurrentUser currentUser;

    public TemplateService(MessageTemplateRepository templates, CurrentUser currentUser) {
        this.templates = templates;
        this.currentUser = currentUser;
    }

    public record Rendered(MessageTemplate template, String subject, String body) {
    }

    @Transactional(readOnly = true)
    public List<MessageTemplate> list(UUID venueId, boolean includeInactive) {
        return templates.findByOrganizationIdOrderByTitleAsc(currentUser.organizationId()).stream()
                .filter(t -> includeInactive || t.isActive())
                .filter(t -> venueId == null || t.getVenueId() == null || t.getVenueId().equals(venueId))
                .toList();
    }

    @Transactional
    public MessageTemplate create(UUID venueId, String title, String subject, String body) {
        return templates.save(new MessageTemplate(currentUser.organizationId(), venueId, title.trim(), subject.trim(), body));
    }

    @Transactional
    public MessageTemplate update(UUID id, String title, String subject, String body, Boolean active) {
        MessageTemplate t = get(id);
        t.update(title == null ? null : title.trim(), subject == null ? null : subject.trim(), body, active);
        return t;
    }

    /** Templates are deactivated, not deleted, so past cancellations still show what was sent. */
    @Transactional
    public void deactivate(UUID id) {
        get(id).update(null, null, null, false);
    }

    @Transactional(readOnly = true)
    public MessageTemplate get(UUID id) {
        return templates.findByIdAndOrganizationId(id, currentUser.organizationId())
                .orElseThrow(() -> ApiException.notFound("Message template", id));
    }

    /** The exact text a guest would receive, for the preview and for sending. */
    @Transactional(readOnly = true)
    public Rendered render(UUID templateId, Reservation r, String timezone) {
        MessageTemplate t = get(templateId);
        if (!t.appliesTo(r.getVenueId())) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "This message is not available for this venue",
                    Map.of("templateId", "inactive or for another venue"));
        }
        Map<String, String> values = values(r, timezone);
        return new Rendered(t, MessageTemplate.render(t.getSubject(), values), MessageTemplate.render(t.getBody(), values));
    }

    static Map<String, String> values(Reservation r, String timezone) {
        ZoneId zone = ZoneId.of(timezone == null ? "Africa/Cairo" : timezone);
        Map<String, String> v = new LinkedHashMap<>();
        v.put("guestName", r.getGuestName());
        v.put("venueName", r.getVenueName());
        v.put("date", DATE.format(r.getServiceDate()));
        v.put("time", TIME.format(r.getArrivalAt().atZone(zone)));
        v.put("slotName", r.getSlotName());
        v.put("partySize", String.valueOf(r.getPartySize()));
        v.put("bookingCode", r.getBookingCode());
        return v;
    }
}
