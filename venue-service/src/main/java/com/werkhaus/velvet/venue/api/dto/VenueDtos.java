package com.werkhaus.velvet.venue.api.dto;

import com.werkhaus.velvet.venue.domain.Venue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class VenueDtos {

    private VenueDtos() {
    }

    static final String SLUG = "^[a-z0-9]+(-[a-z0-9]+)*$";
    static final String SLUG_MSG = "use lower-case letters, digits and single dashes";
    static final String PHONE = "^\\+?[0-9 ()-]{6,20}$";

    public record CreateVenueRequest(
            @NotBlank @Size(min = 2, max = 120) String name,
            @NotBlank @Size(min = 2, max = 60) @Pattern(regexp = SLUG, message = SLUG_MSG) String slug,
            @Size(max = 64) String timezone,
            @NotNull @Min(1) @Max(5000) Integer capacity,
            @Size(max = 500) String description,
            @Size(max = 250) String address,
            @Pattern(regexp = PHONE, message = "is not a valid phone number") String phone,
            @Min(0) @Max(365) Integer bookingWindowDays,
            @Min(0) @Max(240) Integer noShowGraceMinutes,
            Boolean autoConfirmHighCaliber) {
    }

    public record UpdateVenueRequest(
            @Size(min = 2, max = 120) String name,
            @Size(min = 2, max = 60) @Pattern(regexp = SLUG, message = SLUG_MSG) String slug,
            @Size(max = 500) String description,
            @Size(max = 250) String address,
            @Pattern(regexp = PHONE, message = "is not a valid phone number") String phone) {
    }

    /** Full replacement of the booking policy (PUT). */
    public record PolicyRequest(
            @NotBlank @Size(max = 64) String timezone,
            @NotNull @Min(1) @Max(5000) Integer capacity,
            @NotNull @Min(0) @Max(365) Integer bookingWindowDays,
            @NotNull @Min(0) @Max(240) Integer noShowGraceMinutes,
            @NotNull Boolean autoConfirmHighCaliber) {
    }

    public record PolicyResponse(String timezone, int capacity, int bookingWindowDays, int noShowGraceMinutes,
                                 boolean autoConfirmHighCaliber) {

        public static PolicyResponse of(Venue v) {
            return new PolicyResponse(v.getTimezone(), v.getCapacity(), v.getBookingWindowDays(),
                    v.getNoShowGraceMinutes(), v.isAutoConfirmHighCaliber());
        }
    }

    public record VenueResponse(UUID id, String name, String slug, String description, String address, String phone,
                                boolean active, PolicyResponse policy, Instant createdAt) {

        public static VenueResponse of(Venue v) {
            return new VenueResponse(v.getId(), v.getName(), v.getSlug(), v.getDescription(), v.getAddress(),
                    v.getPhone(), v.isActive(), PolicyResponse.of(v), v.getCreatedAt());
        }
    }
}
