package com.werkhaus.velvet.common.error;

import java.util.Map;

/**
 * Base exception for any expected, client-facing failure. Throw it (or a subclass) from the
 * service layer; {@link GlobalExceptionHandler} turns it into an {@link ApiError}.
 */
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;
    private final Map<String, Object> errors;

    public ApiException(ErrorCode errorCode) {
        this(errorCode, errorCode.defaultMessage(), Map.of());
    }

    public ApiException(ErrorCode errorCode, String message) {
        this(errorCode, message, Map.of());
    }

    public ApiException(ErrorCode errorCode, String message, Map<String, Object> errors) {
        this(errorCode, message, errors, null);
    }

    public ApiException(ErrorCode errorCode, String message, Map<String, Object> errors, Throwable cause) {
        super(message == null ? errorCode.defaultMessage() : message, cause);
        this.errorCode = errorCode;
        this.errors = errors == null ? Map.of() : Map.copyOf(errors);
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    public Map<String, Object> errors() {
        return errors;
    }

    public static ApiException notFound(String resource, Object id) {
        return new ApiException(ErrorCode.NOT_FOUND, resource + " not found", Map.of("id", String.valueOf(id)));
    }

    public static ApiException conflict(String message) {
        return new ApiException(ErrorCode.CONFLICT, message);
    }

    public static ApiException forbidden(String message) {
        return new ApiException(ErrorCode.FORBIDDEN, message);
    }

    public static ApiException badRequest(String message) {
        return new ApiException(ErrorCode.BAD_REQUEST, message);
    }

    public static ApiException serviceUnavailable(String service, Throwable cause) {
        return new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                ErrorCode.SERVICE_UNAVAILABLE.defaultMessage(), Map.of("service", service), cause);
    }
}
