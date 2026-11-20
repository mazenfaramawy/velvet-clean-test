package com.werkhaus.velvet.event.api.dto;

import com.werkhaus.velvet.event.domain.Passcode;
import com.werkhaus.velvet.event.domain.TicketType;
import com.werkhaus.velvet.event.service.TicketService;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

/** Ticket types and passcodes (staff). */
public final class TicketDtos {

    private TicketDtos() {
    }

    /** {@code capacity}: 0 or empty for no own limit (the event's places apply). */
    public record CreateTicketTypeBody(
            @NotBlank @Size(max = 60) String name,
            @Size(max = 300) String description,
            @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal price,
            @Min(0) @Max(20000) Integer capacity,
            @Min(1) @Max(20) Integer maxPerRequest,
            Boolean hidden) {
    }

    public record UpdateTicketTypeBody(
            @Size(min = 1, max = 60) String name,
            @Size(max = 300) String description,
            @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal price,
            @Min(0) @Max(20000) Integer capacity,
            @Min(1) @Max(20) Integer maxPerRequest,
            Boolean hidden,
            Boolean active) {
    }

    public record TicketTypeResponse(UUID id, String name, String description, BigDecimal price, Integer capacity,
                                     int maxPerRequest, boolean hidden, boolean active, int issued) {
        public static TicketTypeResponse of(TicketService.TypeView v) {
            TicketType t = v.type();
            return new TicketTypeResponse(t.getId(), t.getName(), t.getDescription(), t.getPrice(), t.getCapacity(),
                    t.getMaxPerRequest(), t.isHidden(), t.isActive(), v.issued());
        }
    }

    /** {@code maxUses}: 0 or empty for unlimited. */
    public record CreatePasscodeBody(
            @NotNull UUID ticketTypeId,
            @NotBlank @Size(min = 3, max = 32) String code,
            @Size(max = 200) String note,
            @Min(0) @Max(100000) Integer maxUses) {
    }

    public record UpdatePasscodeBody(@Size(max = 200) String note, @Min(0) @Max(100000) Integer maxUses, Boolean active) {
    }

    public record PasscodeResponse(UUID id, String code, UUID ticketTypeId, String note, Integer maxUses, int uses, boolean active) {
        public static PasscodeResponse of(Passcode c) {
            return new PasscodeResponse(c.getId(), c.getCode(), c.getTicketTypeId(), c.getNote(), c.getMaxUses(), c.getUses(), c.isActive());
        }
    }
}
