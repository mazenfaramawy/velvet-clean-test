package com.werkhaus.velvet.event.service;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.event.client.VenueClient;
import com.werkhaus.velvet.event.domain.Event;
import com.werkhaus.velvet.event.domain.EventRequest;
import com.werkhaus.velvet.event.domain.EventRequestStatus;
import com.werkhaus.velvet.event.domain.EventStatus;
import com.werkhaus.velvet.event.domain.EventTable;
import com.werkhaus.velvet.event.domain.Pass;
import com.werkhaus.velvet.event.domain.PassStatus;
import com.werkhaus.velvet.event.domain.PaymentStatus;
import com.werkhaus.velvet.event.repository.EventRepository;
import com.werkhaus.velvet.event.repository.EventRequestRepository;
import com.werkhaus.velvet.event.repository.EventTableRepository;
import com.werkhaus.velvet.event.repository.PassRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Event night on the floor plan: staff give each group (a request, or a pass issued by hand) one or more
 * of the venue's tables. One group per table per event; the venue's tables come from venue-service.
 */
@Service
public class EventTableService {

    /** A table and who has it tonight. {@code inside}: people of the group already let in. */
    public record View(EventTable table, Event event, String hostName, int partySize, int inside,
                       EventRequestStatus requestStatus, PaymentStatus paymentStatus, BigDecimal amountDue) {
    }

    private final EventService events;
    private final EventRepository eventRepo;
    private final EventRequestRepository requests;
    private final PassRepository passes;
    private final EventTableRepository tables;
    private final VenueClient venues;
    private final CurrentUser currentUser;

    public EventTableService(EventService events, EventRepository eventRepo, EventRequestRepository requests,
                             PassRepository passes, EventTableRepository tables, VenueClient venues, CurrentUser currentUser) {
        this.events = events;
        this.eventRepo = eventRepo;
        this.requests = requests;
        this.passes = passes;
        this.tables = tables;
        this.venues = venues;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public List<View> forEvent(UUID eventId) {
        Event event = events.get(eventId);
        return views(List.of(event), tables.findByEventIdOrderByTableLabel(event.getId()));
    }

    /** Tonight's event groups at a venue (events on {@code date}, or the evening before running past midnight). */
    @Transactional(readOnly = true)
    public List<View> forVenue(UUID venueId, LocalDate date) {
        List<Event> nights = events.upcoming(venueId).stream()
                .filter(e -> e.getStatus() == EventStatus.ACTIVE)
                .filter(e -> e.getEventDate().equals(date) || e.getEventDate().equals(date.minusDays(1)))
                .toList();
        if (nights.isEmpty()) {
            return List.of();
        }
        return views(nights, tables.findByEventIdIn(nights.stream().map(Event::getId).toList()));
    }

    /**
     * Gives a table to a group. A pass that belongs to a request seats its whole request. The table must be
     * one of the event's venue's active tables, and free for this event (409 names who has it). Giving a group
     * a table it already has changes nothing.
     */
    @Transactional
    public View assign(UUID eventId, UUID tableId, UUID requestId, UUID passId) {
        Event event = events.get(eventId);
        if (event.getStatus() != EventStatus.ACTIVE) {
            throw new ApiException(ErrorCode.CONFLICT, "This event was cancelled");
        }
        if ((requestId == null) == (passId == null)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Choose one group", Map.of("group", "give either requestId or passId"));
        }
        if (passId != null) {
            UUID pid = passId;
            Pass pass = passes.findById(pid).filter(p -> p.getEventId().equals(event.getId()))
                    .orElseThrow(() -> ApiException.notFound("Pass", pid));
            if (pass.getStatus() == PassStatus.REVOKED) {
                throw new ApiException(ErrorCode.CONFLICT, "This pass was revoked");
            }
            if (pass.getRequestId() != null) { // part of a request: the table is the group's
                requestId = pass.getRequestId();
                passId = null;
            }
        }
        if (requestId != null) {
            UUID rid = requestId;
            EventRequest r = requests.findById(rid).filter(x -> x.getEventId().equals(event.getId()))
                    .orElseThrow(() -> ApiException.notFound("Request", rid));
            if (r.getStatus() != EventRequestStatus.PENDING && r.getStatus() != EventRequestStatus.APPROVED) {
                throw new ApiException(ErrorCode.CONFLICT, "Only waiting or approved requests can have a table");
            }
        }
        var existing = tables.findByEventIdAndTableId(event.getId(), tableId);
        if (existing.isPresent()) {
            EventTable t = existing.get();
            if (t.heldBy(requestId, passId)) {
                return views(List.of(event), List.of(t)).get(0);
            }
            View holder = views(List.of(event), List.of(t)).get(0);
            throw new ApiException(ErrorCode.CONFLICT, "Table " + t.getTableLabel() + " is already " + holder.hostName() + "'s tonight",
                    Map.of("tableId", "is taken"));
        }
        VenueClient.Table table = venues.tables(event.getVenueId()).stream()
                .filter(x -> x.id().equals(tableId) && x.active()).findFirst()
                .orElseThrow(() -> new ApiException(ErrorCode.VALIDATION_FAILED, "That table isn't one of this venue's tables",
                        Map.of("tableId", "unknown table")));
        String area = venues.areas(event.getVenueId()).stream().filter(a -> a.id().equals(table.areaId()))
                .map(VenueClient.Area::name).findFirst().orElse(null);
        UUID by = currentUser.principal().userId();
        EventTable t = requestId != null
                ? EventTable.forRequest(event, table.id(), table.label(), area, requestId, by)
                : EventTable.forPass(event, table.id(), table.label(), area, passId, by);
        try {
            t = tables.saveAndFlush(t);
        } catch (DataIntegrityViolationException race) { // someone took it a moment ago
            throw new ApiException(ErrorCode.CONFLICT, "Table " + table.label() + " was just given to another group",
                    Map.of("tableId", "is taken"));
        }
        return views(List.of(event), List.of(t)).get(0);
    }

    @Transactional
    public void free(UUID eventId, UUID tableId) {
        Event event = events.get(eventId);
        tables.findByEventIdAndTableId(event.getId(), tableId).ifPresent(tables::delete);
    }

    /** Labels of a group's tables, for the door and emails. */
    @Transactional(readOnly = true)
    public List<String> labelsFor(UUID requestId, UUID passId) {
        List<EventTable> list = requestId != null ? tables.findByRequestIdOrderByTableLabel(requestId)
                : passId != null ? tables.findByPassIdOrderByTableLabel(passId) : List.of();
        return list.stream().map(EventTable::getTableLabel).toList();
    }

    // -------------------------------------------------------------------------------------------

    private List<View> views(Collection<Event> nights, List<EventTable> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Map<UUID, Event> byId = nights.stream().collect(Collectors.toMap(Event::getId, Function.identity()));
        List<UUID> requestIds = list.stream().map(EventTable::getRequestId).filter(Objects::nonNull).distinct().toList();
        Map<UUID, EventRequest> reqs = requests.findAllById(requestIds).stream()
                .collect(Collectors.toMap(EventRequest::getId, Function.identity()));
        Map<UUID, List<Pass>> passesByRequest = requestIds.isEmpty() ? Map.of()
                : passes.findByRequestIdIn(requestIds).stream().collect(Collectors.groupingBy(Pass::getRequestId));
        List<UUID> passIds = list.stream().map(EventTable::getPassId).filter(Objects::nonNull).distinct().toList();
        Map<UUID, Pass> loose = passes.findAllById(passIds).stream().collect(Collectors.toMap(Pass::getId, Function.identity()));
        return list.stream().map(t -> {
            Event e = byId.getOrDefault(t.getEventId(), eventRepo.findById(t.getEventId()).orElseThrow());
            if (t.getRequestId() != null) {
                EventRequest r = reqs.get(t.getRequestId());
                int inside = passesByRequest.getOrDefault(t.getRequestId(), List.of()).stream()
                        .filter(p -> p.getStatus() != PassStatus.REVOKED).mapToInt(Pass::getAdmitted).sum();
                return new View(t, e, r.getHostName(), r.getPartySize(), inside, r.getStatus(), r.getPaymentStatus(), r.getAmountDue());
            }
            Pass p = loose.get(t.getPassId());
            return new View(t, e, p.getGuestName(), p.getAdmits(), p.getAdmitted(), null, null, BigDecimal.ZERO);
        }).toList();
    }
}
