package com.werkhaus.velvet.common.error;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.Instant;
import java.util.Map;

/**
 * The single error body returned by every Velvet service and the gateway:
 * <pre>{"status":409,"code":"BR-03","message":"Table already booked in this slot","errors":{},"timestamp":"…"}</pre>
 * {@code errors} carries field-level details (e.g. validation) and is always present, possibly empty.
 */
public record ApiError(int status, String code, String message, Map<String, Object> errors,
                       @JsonFormat(shape = JsonFormat.Shape.STRING) Instant timestamp) {

    public ApiError {
        errors = errors == null ? Map.of() : Map.copyOf(errors);
    }

    public static ApiError of(ErrorCode errorCode, String message, Map<String, Object> errors, Instant now) {
        return new ApiError(
                errorCode.status().value(),
                errorCode.code(),
                message == null || message.isBlank() ? errorCode.defaultMessage() : message,
                errors,
                now);
    }

    public static ApiError of(ErrorCode errorCode, Instant now) {
        return of(errorCode, null, null, now);
    }
}
