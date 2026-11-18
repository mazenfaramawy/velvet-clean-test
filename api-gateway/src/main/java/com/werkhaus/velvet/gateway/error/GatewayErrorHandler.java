package com.werkhaus.velvet.gateway.error;

import com.werkhaus.velvet.common.error.ErrorCode;
import java.net.ConnectException;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Converts anything that fails inside the gateway (no route, service down, timeout…) into the
 * shared error format. A downstream service that is unreachable is a 503, never a raw 500.
 */
@Component
@Order(-2) // before Spring Boot's DefaultErrorWebExceptionHandler (-1)
public class GatewayErrorHandler implements ErrorWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GatewayErrorHandler.class);

    private final ApiErrorWriter writer;

    public GatewayErrorHandler(ApiErrorWriter writer) {
        this.writer = writer;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        ErrorCode code = classify(ex);
        if (code == ErrorCode.INTERNAL_ERROR) {
            log.error("Gateway error on {}", exchange.getRequest().getPath(), ex);
        } else if (code == ErrorCode.SERVICE_UNAVAILABLE) {
            log.warn("Downstream unavailable on {}: {}", exchange.getRequest().getPath(), ex.toString());
        }
        return writer.write(exchange, code, null, Map.of());
    }

    static ErrorCode classify(Throwable ex) {
        if (ex instanceof ResponseStatusException rse) {
            return fromStatus(rse.getStatusCode());
        }
        Throwable cause = ex;
        while (cause != null) {
            if (cause instanceof ConnectException || cause instanceof TimeoutException) {
                return ErrorCode.SERVICE_UNAVAILABLE;
            }
            cause = cause.getCause();
        }
        return ErrorCode.INTERNAL_ERROR;
    }

    private static ErrorCode fromStatus(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> ErrorCode.BAD_REQUEST;
            case 401 -> ErrorCode.UNAUTHORIZED;
            case 403 -> ErrorCode.FORBIDDEN;
            case 404 -> ErrorCode.NOT_FOUND;
            case 405 -> ErrorCode.METHOD_NOT_ALLOWED;
            case 429 -> ErrorCode.RATE_LIMITED;
            case 502, 503, 504 -> ErrorCode.SERVICE_UNAVAILABLE;
            default -> status.is4xxClientError() ? ErrorCode.BAD_REQUEST : ErrorCode.INTERNAL_ERROR;
        };
    }
}
