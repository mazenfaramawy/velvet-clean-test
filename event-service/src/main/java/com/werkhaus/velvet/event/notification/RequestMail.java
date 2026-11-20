package com.werkhaus.velvet.event.notification;

import java.util.UUID;

/** Published inside the transaction; the email goes out only after it commits. */
public record RequestMail(UUID requestId, Kind kind) {

    public enum Kind { REQUEST_RECEIVED, APPROVED, REJECTED }
}
