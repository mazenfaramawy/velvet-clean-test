package com.werkhaus.velvet.guest.api.dto;

import com.werkhaus.velvet.guest.domain.AuditLogEntry;
import com.werkhaus.velvet.guest.domain.Guest;
import com.werkhaus.velvet.guest.domain.GuestCategory;
import com.werkhaus.velvet.guest.domain.GuestNote;
import com.werkhaus.velvet.guest.domain.GuestTag;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class GuestDtos {

    private GuestDtos() {
    }

    static final String COLOR = "^#[0-9A-Fa-f]{6}$";

    // --- guests -----------------------------------------------------------------------------

    public record CreateGuestRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Size(max = 30) String phone,
            @Email @Size(max = 254) String email,
            UUID categoryId) {
    }

    public record UpdateGuestRequest(
            @Size(min = 2, max = 120) String fullName,
            @Size(max = 30) String phone,
            @Email @Size(max = 254) String email) {
    }

    public record CategoryAssignment(UUID categoryId) {
    }

    public record TagAssignment(@NotNull @Size(max = 30) Set<@NotNull UUID> tagIds) {
    }

    public record BlacklistRequest(@NotBlank @Size(max = 300) String reason) {
    }

    public record UnblacklistRequest(@Size(max = 300) String reason) {
    }

    public record CategoryRef(UUID id, String name, String color, boolean highCaliber) {
        static CategoryRef of(GuestCategory c) {
            return c == null ? null : new CategoryRef(c.getId(), c.getName(), c.getColor(), c.isHighCaliber());
        }
    }

    public record TagRef(UUID id, String name, String color) {
        static TagRef of(GuestTag t) {
            return new TagRef(t.getId(), t.getName(), t.getColor());
        }
    }

    public record Blacklist(Instant at, UUID by, String reason, boolean automatic) {
    }

    public record GuestResponse(UUID id, String fullName, String phone, String email, CategoryRef category,
                                List<TagRef> tags, int visitCount, int noShowCount, Instant lastVisitAt,
                                boolean blacklisted, Blacklist blacklist, boolean highCaliber, Instant createdAt) {

        public static GuestResponse of(Guest g) {
            return new GuestResponse(g.getId(), g.getFullName(), g.getPhone(), g.getEmail(), CategoryRef.of(g.getCategory()),
                    g.getTags().stream().sorted(Comparator.comparing(GuestTag::getName)).map(TagRef::of).toList(),
                    g.getVisitCount(), g.getNoShowCount(), g.getLastVisitAt(), g.isBlacklisted(),
                    g.isBlacklisted() ? new Blacklist(g.getBlacklistedAt(), g.getBlacklistedBy(), g.getBlacklistReason(),
                            g.getBlacklistedBy() == null) : null,
                    g.isHighCaliber(), g.getCreatedAt());
        }
    }

    // --- notes ------------------------------------------------------------------------------

    public record NoteRequest(@NotBlank @Size(max = 1000) String body) {
    }

    public record NoteResponse(UUID id, String body, UUID authorId, String authorName, Instant createdAt) {
        public static NoteResponse of(GuestNote n) {
            return new NoteResponse(n.getId(), n.getBody(), n.getAuthorId(), n.getAuthorName(), n.getCreatedAt());
        }
    }

    public record AuditEntryResponse(Instant at, String actorType, UUID actorId, String from, String to, String reason) {
        public static AuditEntryResponse of(AuditLogEntry e) {
            return new AuditEntryResponse(e.getAt(), e.getActorType(), e.getActorId(), e.getFromState(), e.getToState(),
                    e.getReason());
        }
    }

    // --- categories & labels ----------------------------------------------------------------

    public record CategoryRequest(
            @NotBlank @Size(max = 40) String name,
            @Pattern(regexp = COLOR, message = "must be a hex color like #B08D57") String color,
            boolean highCaliber,
            Integer sortOrder) {
    }

    public record CategoryUpdateRequest(
            @Size(min = 1, max = 40) String name,
            @Pattern(regexp = COLOR, message = "must be a hex color like #B08D57") String color,
            Boolean highCaliber,
            Integer sortOrder) {
    }

    public record CategoryResponse(UUID id, String name, String color, boolean highCaliber, int sortOrder) {
        public static CategoryResponse of(GuestCategory c) {
            return new CategoryResponse(c.getId(), c.getName(), c.getColor(), c.isHighCaliber(), c.getSortOrder());
        }
    }

    public record TagRequest(
            @NotBlank @Size(max = 40) String name,
            @Pattern(regexp = COLOR, message = "must be a hex color like #4A1426") String color) {
    }

    public record TagUpdateRequest(
            @Size(min = 1, max = 40) String name,
            @Pattern(regexp = COLOR, message = "must be a hex color like #4A1426") String color) {
    }

    public record TagResponse(UUID id, String name, String color) {
        public static TagResponse of(GuestTag t) {
            return new TagResponse(t.getId(), t.getName(), t.getColor());
        }
    }

    // --- internal (reservation-service) -----------------------------------------------------

    public record FindOrCreateRequest(
            @NotNull UUID organizationId,
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Size(max = 30) String phone,
            @Email @Size(max = 254) String email) {
    }

    /** What a booking needs to know about its guest. */
    public record GuestSummary(UUID id, String fullName, String phone, String email, boolean blacklisted,
                               boolean highCaliber, String categoryName, int visitCount, int noShowCount) {
        public static GuestSummary of(Guest g) {
            return new GuestSummary(g.getId(), g.getFullName(), g.getPhone(), g.getEmail(), g.isBlacklisted(),
                    g.isHighCaliber(), g.getCategory() == null ? null : g.getCategory().getName(),
                    g.getVisitCount(), g.getNoShowCount());
        }
    }

    public record MatchResponse(GuestSummary guest, boolean created) {
    }

    public record CounterRequest(@NotNull UUID reservationId, @NotNull String kind) {
    }

    public record CounterResponse(GuestSummary guest, boolean counted, boolean autoBlacklisted) {
    }
}
