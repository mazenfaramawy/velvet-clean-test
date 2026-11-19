package com.werkhaus.velvet.gateway.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Rate-limit key for public booking requests: the guest's phone, read from the (cached) JSON body.
 * Only the last 9 digits are used, so "0100 123 4567", "+20 100…" and "0020100…" share one bucket.
 * Requires the route to cache the request body first.
 */
public class PhoneKeyResolver implements KeyResolver {

    private final ObjectMapper json;

    public PhoneKeyResolver(ObjectMapper json) {
        this.json = json;
    }

    @Override
    public Mono<String> resolve(ServerWebExchange exchange) {
        Object body = exchange.getAttribute(ServerWebExchangeUtils.CACHED_REQUEST_BODY_ATTR);
        return Mono.just(keyFor(body instanceof String s ? s : null));
    }

    String keyFor(String body) {
        if (body == null || body.isBlank()) {
            return "phone:none";
        }
        try {
            JsonNode phone = json.readTree(body).path("phone");
            String digits = phone.asText("").replaceAll("\\D", "");
            if (digits.length() < 6) {
                return "phone:none";
            }
            return "phone:" + digits.substring(Math.max(0, digits.length() - 9));
        } catch (Exception e) {
            return "phone:none";
        }
    }
}
