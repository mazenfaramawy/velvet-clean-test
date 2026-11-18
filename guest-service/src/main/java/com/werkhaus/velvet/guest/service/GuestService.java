package com.werkhaus.velvet.guest.service;

import com.werkhaus.velvet.common.audit.AuditActor;
import com.werkhaus.velvet.common.audit.Audited;
import com.werkhaus.velvet.common.audit.AuditedResult;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.guest.domain.AuditLogEntry;
import com.werkhaus.velvet.guest.domain.Guest;
import com.werkhaus.velvet.guest.domain.GuestCategory;
import com.werkhaus.velvet.guest.domain.GuestTag;
import com.werkhaus.velvet.guest.repository.AuditLogRepository;
import com.werkhaus.velvet.guest.repository.GuestCategoryRepository;
import com.werkhaus.velvet.guest.repository.GuestRepository;
import com.werkhaus.velvet.guest.repository.GuestTagRepository;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Guest profiles of the caller's organization. Admins and agents read and edit them; only admins
 * change the blacklist. The phone (E.164) is the identity: one profile per phone per organization.
 */
@Service
public class GuestService {

    private final GuestRepository guests;
    private final GuestCategoryRepository categories;
    private final GuestTagRepository tags;
    private final AuditLogRepository auditLog;
    private final PhoneNumbers phones;
    private final CurrentUser currentUser;
    private final AuditActor actor;
    private final Clock clock;

    public GuestService(GuestRepository guests, GuestCategoryRepository categories, GuestTagRepository tags,
                        AuditLogRepository auditLog, PhoneNumbers phones, CurrentUser currentUser, AuditActor actor,
                        Clock clock) {
        this.guests = guests;
        this.categories = categories;
        this.tags = tags;
        this.auditLog = auditLog;
        this.phones = phones;
        this.currentUser = currentUser;
        this.actor = actor;
        this.clock = clock;
    }

    public record Matched(Guest guest, boolean created) {
    }

    /**
     * Search by name or phone ({@code q}), category, label, blacklist. If {@code q} holds 3+ digits it
     * is matched against the phone ("0100 12" finds +2010012…); otherwise against the name.
     */
    @Transactional(readOnly = true)
    public Page<Guest> search(String q, UUID categoryId, UUID tagId, Boolean blacklisted, Pageable pageable) {
        String name = null;
        String digits = null;
        if (q != null && !q.isBlank()) {
            String onlyDigits = q.replaceAll("\\D", "");
            if (onlyDigits.length() >= 3) {
                digits = onlyDigits.replaceFirst("^0+", "");
            } else {
                name = q.trim();
            }
        }
        return guests.search(org(), name, digits, categoryId, tagId, blacklisted, pageable);
    }

    @Transactional(readOnly = true)
    public Guest get(UUID id) {
        return guests.findByIdAndOrganizationId(id, org()).orElseThrow(() -> ApiException.notFound("Guest", id));
    }

    /** Staff creating a profile by hand. An existing phone is a conflict that points at the profile. */
    @Transactional
    public Guest create(String fullName, String rawPhone, String email, UUID categoryId) {
        String phone = phones.normalize(rawPhone);
        guests.findByOrganizationIdAndPhone(org(), phone).ifPresent(existing -> {
            throw new ApiException(ErrorCode.CONFLICT, "A guest with this phone already exists",
                    Map.of("phone", "already registered", "guestId", existing.getId().toString()));
        });
        Guest guest = new Guest(org(), fullName.trim(), phone, blankToNull(email));
        if (categoryId != null) {
            guest.categorize(category(categoryId));
        }
        return guests.save(guest);
    }

    /**
     * BR-12 find-or-create, used by reservation-service for every booking. Race-free: the insert
     * is "on conflict do nothing", then the single profile for that phone is read back.
     */
    @Transactional
    public Matched findOrCreate(UUID organizationId, String fullName, String rawPhone, String email) {
        String phone = phones.normalize(rawPhone);
        int inserted = guests.insertIfAbsent(UUID.randomUUID(), organizationId, fullName.trim(), phone,
                blankToNull(email), clock.instant());
        Guest guest = guests.findByOrganizationIdAndPhone(organizationId, phone).orElseThrow();
        if (inserted == 0) {
            guest.fillEmailIfMissing(blankToNull(email));
        }
        return new Matched(guest, inserted == 1);
    }

    @Transactional
    public Guest update(UUID id, String fullName, String rawPhone, String email) {
        Guest guest = get(id);
        String phone = null;
        if (rawPhone != null) {
            phone = phones.normalize(rawPhone);
            if (!phone.equals(guest.getPhone())) {
                guests.findByOrganizationIdAndPhone(org(), phone).ifPresent(other -> {
                    throw new ApiException(ErrorCode.CONFLICT, "Another guest has this phone",
                            Map.of("phone", "already registered", "guestId", other.getId().toString()));
                });
            }
        }
        guest.updateProfile(fullName == null ? null : fullName.trim(), phone, email);
        return guest;
    }

    @Transactional
    public Guest setCategory(UUID id, UUID categoryId) {
        Guest guest = get(id);
        guest.categorize(categoryId == null ? null : category(categoryId));
        return guest;
    }

    @Transactional
    public Guest replaceTags(UUID id, Set<UUID> tagIds) {
        Guest guest = get(id);
        guest.replaceTags(tags(tagIds));
        return guest;
    }

    @Transactional
    public Guest addTag(UUID id, UUID tagId) {
        Guest guest = get(id);
        Set<GuestTag> next = new HashSet<>(guest.getTags());
        next.add(tags.findByIdAndOrganizationId(tagId, org()).orElseThrow(() -> ApiException.notFound("Label", tagId)));
        guest.replaceTags(next);
        return guest;
    }

    @Transactional
    public Guest removeTag(UUID id, UUID tagId) {
        Guest guest = get(id);
        guest.replaceTags(guest.getTags().stream().filter(t -> !t.getId().equals(tagId)).toList());
        return guest;
    }

    // --- blacklist (ADMIN) ------------------------------------------------------------------

    @Audited
    @Transactional
    public AuditedResult<Guest> blacklist(UUID id, String reason) {
        Guest guest = get(id);
        guest.blacklist(currentUser.principal().userId(), reason, clock.instant());
        return AuditedResult.of(guest, actor.event(guest.getOrganizationId(), "Guest", id, "ALLOWED", "BLACKLISTED", reason));
    }

    @Audited
    @Transactional
    public AuditedResult<Guest> unblacklist(UUID id, String reason) {
        Guest guest = get(id);
        guest.unblacklist();
        return AuditedResult.of(guest, actor.event(guest.getOrganizationId(), "Guest", id, "BLACKLISTED", "ALLOWED", reason));
    }

    @Transactional(readOnly = true)
    public List<AuditLogEntry> auditTrail(UUID id) {
        get(id);
        return auditLog.findByEntityIdOrderByAtAsc(id);
    }

    // --- helpers ----------------------------------------------------------------------------

    private GuestCategory category(UUID categoryId) {
        return categories.findByIdAndOrganizationId(categoryId, org())
                .orElseThrow(() -> new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of("categoryId", "unknown category")));
    }

    private List<GuestTag> tags(Set<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<GuestTag> found = tags.findByOrganizationIdAndIdIn(org(), ids);
        if (found.size() != ids.size()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of("tagIds", "contains unknown labels"));
        }
        return found;
    }

    private UUID org() {
        return currentUser.organizationId();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
