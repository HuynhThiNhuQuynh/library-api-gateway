/*
 * Vai trò: giới hạn các API đã match route, trước khi xác minh JWT/introspection.
 * Không tin X-Forwarded-For, Forwarded hay header IP do client tự cung cấp.
 */
package com.libhub.gateway.operations;

import com.libhub.gateway.config.GatewayOperationsProperties;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
final class GatewayRateLimitFilter implements GlobalFilter, Ordered {
    private final FixedWindowRateLimiter limiter;

    GatewayRateLimitFilter(GatewayOperationsProperties properties) {
        limiter = new FixedWindowRateLimiter(properties.requestsPerMinute(),
                properties.authRequestsPerMinute(), properties.maxTrackedClients(), System::nanoTime);
    }

    @Override public int getOrder() { return -200; }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        var remote = exchange.getRequest().getRemoteAddress();
        String peer = remote != null && remote.getAddress() != null
                ? remote.getAddress().getHostAddress() : "unknown";
        Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
        var decision = limiter.acquire(peer, route != null && "user-auth-post".equals(route.getId()));
        if (decision.allowed()) return chain.filter(exchange);
        exchange.getResponse().getHeaders().set(HttpHeaders.RETRY_AFTER, Long.toString(decision.retryAfter()));
        return GatewayErrorResponse.write(exchange, 429, "RATE_LIMIT_EXCEEDED",
                "Quá nhiều yêu cầu. Vui lòng thử lại sau.");
    }
}
