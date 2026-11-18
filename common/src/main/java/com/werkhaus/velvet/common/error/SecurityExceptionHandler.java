package com.werkhaus.velvet.common.error;

import java.time.Clock;
import java.time.Instant;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Security failures raised inside controllers (e.g. a failing {@code @PreAuthorize}). Ordered before
 * {@link GlobalExceptionHandler} so its catch-all {@code Exception} handler doesn't swallow them.
 * Failures raised in the filter chain are written by {@code ApiErrorSecurityHandlers} instead.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SecurityExceptionHandler {

    private final Clock clock;

    public SecurityExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(ErrorCode.FORBIDDEN.status())
                .body(ApiError.of(ErrorCode.FORBIDDEN, Instant.now(clock)));
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ApiError> handleAuthentication(AuthenticationException ex) {
        return ResponseEntity.status(ErrorCode.UNAUTHORIZED.status())
                .body(ApiError.of(ErrorCode.UNAUTHORIZED, Instant.now(clock)));
    }
}
