package com.werkhaus.velvet.gateway.filter;

import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.gateway.error.ApiErrorWriter;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * The built-in rate limiter answers 429 with an empty body. This gives that response the shared
 * error format so the booking page can show a friendly "slow down" message.
 */
@Component
public class RateLimitResponseFilter implements WebFilter {

    private final ApiErrorWriter writer;

    public RateLimitResponseFilter(ApiErrorWriter writer) {
        this.writer = writer;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpResponse original = exchange.getResponse();
        ServerHttpResponseDecorator decorated = new ServerHttpResponseDecorator(original) {
            @Override
            public Mono<Void> setComplete() {
                if (HttpStatus.TOO_MANY_REQUESTS.equals(getStatusCode())) {
                    return writer.write(exchange, ErrorCode.RATE_LIMITED);
                }
                return super.setComplete();
            }
        };
        return chain.filter(exchange.mutate().response(decorated).build());
    }
}
