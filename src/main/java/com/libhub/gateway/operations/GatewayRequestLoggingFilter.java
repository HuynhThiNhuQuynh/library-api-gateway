/*
 * Vai trò: sinh request ID mới cho từng request, chuyển sang service,
 * trả lại client và log method/route/status/thời gian tới response headers.
 * Không log URL, query, body, cookie, token, API key hay IP người dùng.
 */
package com.libhub.gateway.operations;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
final class GatewayRequestLoggingFilter implements WebFilter {
    private static final Logger LOG = LoggerFactory.getLogger(GatewayRequestLoggingFilter.class);
    static final String HEADER = "X-Request-Id";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String id = UUID.randomUUID().toString();
        long start = System.nanoTime();
        var request = exchange.getRequest().mutate().headers(h -> h.set(HEADER, id)).build();
        var current = exchange.mutate().request(request).build();
        current.getResponse().beforeCommit(() -> {
            current.getResponse().getHeaders().set(HEADER, id);
            Route route = current.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
            var status = current.getResponse().getStatusCode();
            LOG.info("gateway requestId={} method={} route={} status={} headerMs={}",
                    id, request.getMethod(), route == null ? "unmatched" : route.getId(),
                    status == null ? 200 : status.value(),
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
            return Mono.empty();
        });
        return chain.filter(current);
    }
}
