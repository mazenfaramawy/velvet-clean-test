package com.werkhaus.velvet.event.api.dto;

import com.werkhaus.velvet.event.domain.EventRequestStatus;
import com.werkhaus.velvet.event.domain.PaymentStatus;
import com.werkhaus.velvet.event.service.EventTableService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Event groups at tables. */
public final class TableDtos {

    private TableDtos() {
    }

    /** Give a table to one group: a request, or a pass issued by hand (a request's pass seats its whole request). */
    public record AssignTableBody(UUID requestId, UUID passId) {
    }

    public record EventTableResponse(UUID eventId, String eventName, Instant startsAt, Instant endsAt, UUID tableId,
                                     String tableLabel, String areaName, String groupKind, UUID groupId, String hostName,
                                     int partySize, int inside, EventRequestStatus requestStatus, PaymentStatus paymentStatus,
                                     BigDecimal amountDue, String currency) {

        public static EventTableResponse of(EventTableService.View v) {
            var t = v.table();
            boolean request = t.getRequestId() != null;
            return new EventTableResponse(v.event().getId(), v.event().getName(), v.event().getStartsAt(), v.event().getEndsAt(),
                    t.getTableId(), t.getTableLabel(), t.getAreaName(), request ? "REQUEST" : "PASS",
                    request ? t.getRequestId() : t.getPassId(), v.hostName(), v.partySize(), v.inside(), v.requestStatus(),
                    v.paymentStatus(), v.amountDue(), v.event().getCurrency());
        }
    }
}
