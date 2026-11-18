package com.werkhaus.velvet.common.error;

import org.springframework.http.HttpStatus;

/**
 * Every error the platform can return. The {@link #code()} string is what clients see in the
 * {@code code} field of {@link ApiError}; business rules keep their spec IDs (BR-01 … BR-14) so
 * logs, tests and the UI all speak the same language.
 */
public enum ErrorCode {

    // --- Business rules (see docs: "Business rules") -------------------------------------
    BR_01("BR-01", HttpStatus.BAD_REQUEST, "Reservation is outside the venue's time slots for that date"),
    BR_02("BR-02", HttpStatus.CONFLICT, "Slot has no remaining capacity"),
    BR_03("BR-03", HttpStatus.CONFLICT, "Table already booked in this slot"),
    BR_04("BR-04", HttpStatus.BAD_REQUEST, "Party size does not fit this table"),
    BR_05("BR-05", HttpStatus.BAD_REQUEST, "Date is outside the booking window"),
    BR_06("BR-06", HttpStatus.FORBIDDEN, "Guest is not allowed to book"),
    BR_07("BR-07", HttpStatus.CONFLICT, "Only requested reservations can be approved or declined"),
    BR_08("BR-08", HttpStatus.CONFLICT, "No-show can only be marked on a confirmed reservation after the grace period"),
    BR_09("BR-09", HttpStatus.OK, "Guest auto-blacklisted after repeated no-shows"),
    BR_10("BR-10", HttpStatus.BAD_REQUEST, "Attendance does not add up to a valid party"),
    BR_11("BR-11", HttpStatus.CONFLICT, "Pass already used or not valid today"),
    BR_12("BR-12", HttpStatus.BAD_REQUEST, "Phone number is not valid"),
    BR_13("BR-13", HttpStatus.CONFLICT, "This phone already has an active reservation in this slot"),
    BR_14("BR-14", HttpStatus.FORBIDDEN, "Account is pending approval"),

    // --- Identity ------------------------------------------------------------------------
    INVALID_CREDENTIALS("INVALID_CREDENTIALS", HttpStatus.UNAUTHORIZED, "Email or password is incorrect"),
    ACCOUNT_LOCKED("ACCOUNT_LOCKED", HttpStatus.TOO_MANY_REQUESTS,
            "Too many failed sign-in attempts. Try again in a few minutes"),
    ACCOUNT_DEACTIVATED("ACCOUNT_DEACTIVATED", HttpStatus.FORBIDDEN, "Account is deactivated"),
    ORGANIZATION_SUSPENDED("ORGANIZATION_SUSPENDED", HttpStatus.FORBIDDEN, "Organization is suspended"),
    INVALID_REFRESH_TOKEN("INVALID_REFRESH_TOKEN", HttpStatus.UNAUTHORIZED, "Session expired, please sign in again"),
    INVALID_INVITE_CODE("INVALID_INVITE_CODE", HttpStatus.BAD_REQUEST, "Invite code is invalid or expired"),

    // --- Generic -------------------------------------------------------------------------
    VALIDATION_FAILED("VALIDATION_FAILED", HttpStatus.BAD_REQUEST, "Request validation failed"),
    BAD_REQUEST("BAD_REQUEST", HttpStatus.BAD_REQUEST, "Malformed request"),
    UNAUTHORIZED("UNAUTHORIZED", HttpStatus.UNAUTHORIZED, "Authentication required"),
    FORBIDDEN("FORBIDDEN", HttpStatus.FORBIDDEN, "You do not have access to this resource"),
    NOT_FOUND("NOT_FOUND", HttpStatus.NOT_FOUND, "Resource not found"),
    METHOD_NOT_ALLOWED("METHOD_NOT_ALLOWED", HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed"),
    CONFLICT("CONFLICT", HttpStatus.CONFLICT, "Request conflicts with the current state"),
    INVALID_TRANSITION("INVALID_TRANSITION", HttpStatus.CONFLICT, "Status change not allowed"),
    RATE_LIMITED("RATE_LIMITED", HttpStatus.TOO_MANY_REQUESTS, "Too many requests, please slow down"),
    SERVICE_UNAVAILABLE("SERVICE_UNAVAILABLE", HttpStatus.SERVICE_UNAVAILABLE,
            "A required service is temporarily unavailable, nothing was saved. Please retry"),
    INTERNAL_ERROR("INTERNAL_ERROR", HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error");

    private final String code;
    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(String code, HttpStatus status, String defaultMessage) {
        this.code = code;
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public String code() {
        return code;
    }

    public HttpStatus status() {
        return status;
    }

    public String defaultMessage() {
        return defaultMessage;
    }

    public boolean isBusinessRule() {
        return code.startsWith("BR-");
    }
}
