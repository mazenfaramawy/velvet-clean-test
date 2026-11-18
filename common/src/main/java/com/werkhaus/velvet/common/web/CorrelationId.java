package com.werkhaus.velvet.common.web;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * One ID follows a request from the gateway through every Feign hop and appears in every JSON
 * log line ({@code correlationId}), so a single request can be traced end to end.
 */
public final class CorrelationId {

    public static final String HEADER = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";

    /** Accept caller-supplied IDs only if they look sane, so logs can't be polluted. */
    private static final Pattern SAFE = Pattern.compile("^[A-Za-z0-9\\-_.]{8,64}$");

    private CorrelationId() {
    }

    public static String sanitizeOrGenerate(String candidate) {
        if (candidate != null && SAFE.matcher(candidate).matches()) {
            return candidate;
        }
        return UUID.randomUUID().toString();
    }
}
