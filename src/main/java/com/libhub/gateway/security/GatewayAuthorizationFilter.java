/*
 * FILE: GatewayAuthorizationFilter.java
 * Vai trò: thực thi Authentication + RBAC dựa trên metadata accessPolicy
 * của route ĐÃ MATCH. Chạy trước filter gửi request tới microservice.
 * PUBLIC không yêu cầu token (đăng nhập, refresh, logout, danh mục sách).
 * Protected: verify RS256 -> introspection -> role -> forward JWT gốc.
 */
package com.libhub.gateway.security;

import java.util.List;
import java.util.regex.Pattern;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import static com.libhub.gateway.security.GatewaySecurityException.Reason.*;

@Component
final class GatewayAuthorizationFilter implements GlobalFilter, Ordered {
    private static final Pattern BEARER = Pattern.compile(
            "^Bearer ([A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+)$",
            Pattern.CASE_INSENSITIVE);

    private final AccessTokenVerifier verifier;
    private final UserIntrospectionClient introspection;

    GatewayAuthorizationFilter(AccessTokenVerifier verifier, UserIntrospectionClient introspection) {
        this.verifier = verifier;
        this.introspection = introspection;
    }

    @Override
    public int getOrder() {
        // Route đã được chọn khi GlobalFilter chạy; kiểm tra trước Netty routing.
        return -100;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return Mono.<Void>defer(() -> {
            Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
            AccessPolicy policy = AccessPolicy.fromMetadata(
                    route == null ? null : route.getMetadata().get("accessPolicy"));

            if (policy == AccessPolicy.PUBLIC) {
                // Không introspect kể cả access token cũ trên refresh/logout.
                return chain.filter(exchange);
            }

            String token = bearer(exchange.getRequest().getHeaders().get(HttpHeaders.AUTHORIZATION));
            // Verify chữ ký là thao tác CPU; tách khỏi event loop.
            return Mono.fromCallable(() -> verifier.verify(token))
                    .subscribeOn(Schedulers.boundedElastic())
                    .flatMap(verified -> introspection.currentRoles(token, verified))
                    .flatMap(roles -> {
                        if (!policy.allows(roles)) {
                            return Mono.<Void>error(new GatewaySecurityException(ACCESS_DENIED));
                        }
                        // Không tự cấp token hoặc tạo X-User-Id/X-User-Role.
                        // Microservice tiếp tục xác thực và kiểm tra ownership.
                        return chain.filter(exchange);
                    });
        }).onErrorResume(GatewaySecurityException.class,
                ex -> SecurityErrorResponse.write(exchange, ex.reason()));
    }

    static String bearer(List<String> values) {
        if (values == null || values.isEmpty()) {
            throw new GatewaySecurityException(AUTHENTICATION_REQUIRED);
        }
        if (values.size() != 1 || values.get(0) == null || values.get(0).length() > 8200) {
            throw new GatewaySecurityException(ACCESS_TOKEN_INVALID);
        }
        var match = BEARER.matcher(values.get(0));
        if (!match.matches()) throw new GatewaySecurityException(ACCESS_TOKEN_INVALID);
        return match.group(1);
    }
}
