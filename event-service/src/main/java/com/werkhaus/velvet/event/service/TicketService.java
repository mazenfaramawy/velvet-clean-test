package com.werkhaus.velvet.event.service;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.event.domain.Event;
import com.werkhaus.velvet.event.domain.Passcode;
import com.werkhaus.velvet.event.domain.TicketType;
import com.werkhaus.velvet.event.repository.PassRepository;
import com.werkhaus.velvet.event.repository.PasscodeRepository;
import com.werkhaus.velvet.event.repository.TicketTypeRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** An event's ticket types and the passcodes that unlock hidden ones. */
@Service
public class TicketService {

    private final EventService events;
    private final TicketTypeRepository types;
    private final PasscodeRepository codes;
    private final PassRepository passes;
    private final CurrentUser currentUser;

    public TicketService(EventService events, TicketTypeRepository types, PasscodeRepository codes, PassRepository passes,
                         CurrentUser currentUser) {
        this.events = events;
        this.types = types;
        this.codes = codes;
        this.passes = passes;
        this.currentUser = currentUser;
    }

    public record TypeView(TicketType type, int issued) {
    }

    // --- staff ---------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<TypeView> types(UUID eventId) {
        events.get(eventId);
        return types.findByEventIdOrderBySortOrderAscCreatedAtAsc(eventId).stream()
                .map(t -> new TypeView(t, passes.issuedOfType(t.getId()))).toList();
    }

    @Transactional
    public TypeView create(UUID eventId, String name, String description, BigDecimal price, Integer capacity,
                           Integer maxPerRequest, Boolean hidden) {
        Event e = events.get(eventId);
        if (!e.isActive()) {
            throw new ApiException(ErrorCode.CONFLICT, "This event is cancelled");
        }
        int order = types.findByEventIdOrderBySortOrderAscCreatedAtAsc(eventId).size();
        TicketType t = new TicketType(e, name, description, price == null ? BigDecimal.ZERO : price,
                capacity, maxPerRequest == null ? 10 : maxPerRequest, Boolean.TRUE.equals(hidden), order);
        return new TypeView(types.save(t), 0);
    }

    @Transactional
    public TypeView update(UUID typeId, String name, String description, BigDecimal price, Integer capacity,
                           Integer maxPerRequest, Boolean hidden, Boolean active) {
        TicketType t = loadType(typeId);
        int issued = passes.issuedOfType(typeId);
        if (price != null && issued > 0 && price.compareTo(t.getPrice()) != 0) {
            throw new ApiException(ErrorCode.CONFLICT, "Tickets of this type are already given out at "
                    + t.getPrice().stripTrailingZeros().toPlainString() + ": add a new type for a new price",
                    Map.of("price", "fixed once tickets are given out"));
        }
        t.update(name, description, price, capacity, maxPerRequest, hidden, active, issued);
        return new TypeView(types.save(t), issued);
    }

    @Transactional(readOnly = true)
    public List<Passcode> passcodes(UUID eventId) {
        events.get(eventId);
        return codes.findByEventIdOrderByCreatedAtAsc(eventId);
    }

    @Transactional
    public Passcode createPasscode(UUID eventId, UUID typeId, String code, String note, Integer maxUses) {
        Event e = events.get(eventId);
        TicketType t = loadType(typeId);
        if (!t.getEventId().equals(e.getId())) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of("ticketTypeId", "not a ticket type of this event"));
        }
        String normalised = Passcode.normalise(code);
        if (!normalised.matches("[A-Z0-9-]{3,32}")) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, null, Map.of("code", "3 to 32 letters, numbers or dashes"));
        }
        if (codes.existsByEventIdAndCode(eventId, normalised)) {
            throw new ApiException(ErrorCode.CONFLICT, "This event already has the code " + normalised, Map.of("code", "already used"));
        }
        return codes.save(new Passcode(e, t, normalised, note, maxUses));
    }

    @Transactional
    public Passcode updatePasscode(UUID id, String note, Integer maxUses, Boolean active) {
        Passcode c = codes.findByIdAndOrganizationId(id, currentUser.organizationId())
                .orElseThrow(() -> ApiException.notFound("Passcode", id));
        events.get(c.getEventId());
        c.update(note, maxUses, active);
        return codes.save(c);
    }

    private TicketType loadType(UUID id) {
        TicketType t = types.findByIdAndOrganizationId(id, currentUser.organizationId())
                .orElseThrow(() -> ApiException.notFound("Ticket type", id));
        events.get(t.getEventId()); // venue access
        return t;
    }

    // --- public page ---------------------------------------------------------------------------

    /** What a guest can pick without a passcode, with whether each is sold out. */
    @Transactional(readOnly = true)
    public List<TypeView> publicTypes(Event e) {
        return types.findByEventIdOrderBySortOrderAscCreatedAtAsc(e.getId()).stream()
                .filter(t -> t.isActive() && !t.isHidden())
                .map(t -> new TypeView(t, passes.issuedOfType(t.getId()))).toList();
    }

    /** "I have a passcode": the hidden type it unlocks, or 404 if the code is wrong, off or used up. */
    @Transactional(readOnly = true)
    public TypeView unlock(Event e, String code) {
        Passcode c = codes.findByEventIdAndCode(e.getId(), Passcode.normalise(code)).filter(Passcode::usable)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "This passcode isn't valid or has been used up",
                        Map.of("passcode", "not valid")));
        TicketType t = types.findById(c.getTicketTypeId()).filter(TicketType::isActive)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "This passcode isn't valid any more", Map.of("passcode", "not valid")));
        return new TypeView(t, passes.issuedOfType(t.getId()));
    }
}
