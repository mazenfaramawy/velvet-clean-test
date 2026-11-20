package com.werkhaus.velvet.event.service;

import com.werkhaus.velvet.event.domain.Event;
import com.werkhaus.velvet.event.domain.EventRequest;
import com.werkhaus.velvet.event.domain.EventRequestGuest;
import com.werkhaus.velvet.event.domain.EventRequestStatus;
import com.werkhaus.velvet.event.domain.EventTable;
import com.werkhaus.velvet.event.domain.Gender;
import com.werkhaus.velvet.event.domain.Pass;
import com.werkhaus.velvet.event.domain.PassStatus;
import com.werkhaus.velvet.event.domain.PaymentStatus;
import com.werkhaus.velvet.event.domain.TicketType;
import com.werkhaus.velvet.event.repository.EventRequestRepository;
import com.werkhaus.velvet.event.repository.EventTableRepository;
import com.werkhaus.velvet.event.repository.PassRepository;
import com.werkhaus.velvet.event.repository.TicketTypeRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * An event's numbers, the way a promoter reads them: tickets confirmed (paid / free of charge),
 * people waiting for approval or for payment, sales, who is inside, and the same per ticket type
 * and by gender. Events hold hundreds of passes, so it is counted in memory from one read of each.
 */
@Service
public class DashboardService {

    private final EventService events;
    private final PassRepository passes;
    private final EventRequestRepository requests;
    private final TicketTypeRepository types;
    private final EventTableRepository tables;

    public DashboardService(EventService events, PassRepository passes, EventRequestRepository requests, TicketTypeRepository types,
                            EventTableRepository tables) {
        this.tables = tables;
        this.events = events;
        this.passes = passes;
        this.requests = requests;
        this.types = types;
    }

    public record TypeRow(UUID ticketTypeId, String name, BigDecimal price, Integer capacity, int confirmed, int waiting,
                          int inside, BigDecimal sales) {
    }

    /**
     * {@code seated}/{@code standing}: confirmed people whose group has a table, and the rest;
     * {@code insideSeated}/{@code insideStanding} the same for people already in; {@code tables}: tables given out.
     */
    public record Dashboard(String currency, int capacity, int confirmed, int paid, int foc, int waitingApproval,
                            int waitingPayment, BigDecimal sales, BigDecimal outstanding, int inside, int insideMen,
                            int insideWomen, int men, int women, int genderUnknown, List<TypeRow> byType,
                            int seated, int standing, int insideSeated, int insideStanding, int tables) {
    }

    @Transactional(readOnly = true)
    public Dashboard forEvent(UUID eventId) {
        Event e = events.get(eventId);
        List<Pass> live = passes.findByEventId(eventId).stream().filter(p -> p.getStatus() != PassStatus.REVOKED).toList();
        List<EventRequest> reqs = requests.findByEventIdOrderByCreatedAtAsc(eventId);
        Map<UUID, EventRequest> byId = reqs.stream().collect(Collectors.toMap(EventRequest::getId, Function.identity()));
        List<TicketType> ts = types.findByEventIdOrderBySortOrderAscCreatedAtAsc(eventId);

        List<EventTable> given = tables.findByEventIdOrderByTableLabel(eventId);
        Set<UUID> seatedRequests = given.stream().map(EventTable::getRequestId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<UUID> seatedPasses = given.stream().map(EventTable::getPassId).filter(Objects::nonNull).collect(Collectors.toSet());
        int seated = 0, insideSeated = 0;
        int confirmed = 0, paid = 0, foc = 0, waitingPayment = 0, inside = 0, insideMen = 0, insideWomen = 0;
        int men = 0, women = 0, unknown = 0;
        BigDecimal sales = BigDecimal.ZERO, outstanding = BigDecimal.ZERO;
        Map<UUID, int[]> counts = new HashMap<>();          // type → confirmed, waiting, inside
        Map<UUID, BigDecimal> typeSales = new HashMap<>();
        for (Pass p : live) {
            if (p.getRequestId() != null ? seatedRequests.contains(p.getRequestId()) : seatedPasses.contains(p.getId())) {
                seated += p.getAdmits();
                insideSeated += p.getAdmitted();
            }
            confirmed += p.getAdmits();
            inside += p.getAdmitted();
            insideMen += p.getAdmittedMale();
            insideWomen += p.getAdmittedFemale();
            if (p.getGender() == Gender.MALE) {
                men += p.getAdmits();
            } else if (p.getGender() == Gender.FEMALE) {
                women += p.getAdmits();
            } else {
                unknown += p.getAdmits();
            }
            EventRequest r = p.getRequestId() == null ? null : byId.get(p.getRequestId());
            boolean isPaid = p.getPrice().signum() > 0 && (r == null || r.getPaymentStatus() == PaymentStatus.PAID);
            if (p.getPrice().signum() == 0) {
                foc += p.getAdmits();
            } else if (isPaid) {
                paid += p.getAdmits();
                sales = sales.add(p.getPrice());
                typeSales.merge(key(p.getTicketTypeId()), p.getPrice(), BigDecimal::add);
            } else {
                waitingPayment += p.getAdmits();
                outstanding = outstanding.add(p.getPrice());
            }
            int[] c = counts.computeIfAbsent(key(p.getTicketTypeId()), k -> new int[3]);
            c[0] += p.getAdmits();
            c[2] += p.getAdmitted();
        }
        int waitingApproval = 0;
        for (EventRequest r : reqs) {
            if (r.getStatus() != EventRequestStatus.PENDING) {
                continue;
            }
            waitingApproval += r.getPartySize();
            counts.computeIfAbsent(key(r.getHostTicketTypeId()), k -> new int[3])[1]++;
            for (EventRequestGuest g : r.getGuests()) {
                counts.computeIfAbsent(key(g.getTicketTypeId()), k -> new int[3])[1]++;
            }
        }
        List<TypeRow> rows = new ArrayList<>();
        for (TicketType t : ts) {
            int[] c = counts.getOrDefault(t.getId(), new int[3]);
            rows.add(new TypeRow(t.getId(), t.getName(), t.getPrice(), t.getCapacity(), c[0], c[1], c[2],
                    typeSales.getOrDefault(t.getId(), BigDecimal.ZERO)));
        }
        int[] none = counts.get(NONE);
        if (none != null) {
            rows.add(new TypeRow(null, null, BigDecimal.ZERO, null, none[0], none[1], none[2], BigDecimal.ZERO));
        }
        return new Dashboard(e.getCurrency(), e.getCapacity(), confirmed, paid, foc, waitingApproval, waitingPayment,
                sales, outstanding, inside, insideMen, insideWomen, men, women, unknown, rows,
                seated, confirmed - seated, insideSeated, inside - insideSeated, given.size());
    }

    private static final UUID NONE = new UUID(0, 0);

    private static UUID key(UUID ticketTypeId) {
        return ticketTypeId == null ? NONE : ticketTypeId;
    }
}
