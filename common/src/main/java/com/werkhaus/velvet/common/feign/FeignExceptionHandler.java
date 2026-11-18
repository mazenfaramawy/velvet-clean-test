package com.werkhaus.velvet.common.feign;

import com.werkhaus.velvet.common.error.ApiError;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import feign.FeignException;
import feign.RetryableException;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Failures of service-to-service calls. A circuit breaker wraps the real cause; client errors
 * (ApiException from the decoder) keep their code, everything else is a 503: the dependency is
 * down or too slow, and because remote calls happen before any local write, nothing was saved.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class FeignExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(FeignExceptionHandler.class);

    private final Clock clock;

    public FeignExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    @ExceptionHandler(NoFallbackAvailableException.class)
    ResponseEntity<ApiError> handleBreaker(NoFallbackAvailableException ex) {
        Throwable cause = ex.getCause();
        while (cause != null) {
            if (cause instanceof ApiException api) {
                return respond(api.errorCode(), api.getMessage(), api.errors());
            }
            cause = cause.getCause();
        }
        return unavailable(ex);
    }

    @ExceptionHandler({RetryableException.class, FeignException.class})
    ResponseEntity<ApiError> handleFeign(Exception ex) {
        return unavailable(ex);
    }

    private ResponseEntity<ApiError> unavailable(Exception ex) {
        log.warn("Downstream call failed: {}", ex.toString());
        return respond(ErrorCode.SERVICE_UNAVAILABLE, null, Map.of());
    }

    private ResponseEntity<ApiError> respond(ErrorCode code, String message, Map<String, Object> errors) {
        return ResponseEntity.status(code.status()).body(ApiError.of(code, message, errors, Instant.now(clock)));
    }
}
