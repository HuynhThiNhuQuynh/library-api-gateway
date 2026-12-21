/*
 * Vai trò: loại bỏ header danh tính/khóa nội bộ không đáng tin trước khi match route.
 * Các path hiện hành đều dùng ASCII (ID số, UUID hoặc tên hạng);
 * từ chối path mã hóa/mơ hồ thay vì để Gateway và backend hiểu khác nhau.
 * Query string, body và Authorization gốc vẫn giữ nguyên.
 */
package com.libhub.gateway.security;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
final class ClientRequestBoundaryFilter implements WebFilter {
    private static final String[] UNTRUSTED_HEADERS = {
            "X-Internal-Api-Key", "X-Internal-Service-Token", "X-Admin-Access-Token",
            "X-Internal-Service", "X-Service-Name", "X-User-Id", "X-User-Role", "X-User-Roles",
            "X-User-Status", "X-Role", "X-Roles", "X-Authenticated-User",
            "X-Authenticated-User-Id", "X-Authenticated-User-Roles", "X-Forwarded-User"
    };

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getURI().getRawPath();
        if (ambiguousPath(path)) {
            return SecurityErrorResponse.write(exchange, GatewaySecurityException.Reason.INVALID_PATH);
        }

        var request = exchange.getRequest().mutate().headers(headers -> {
            for (String name : UNTRUSTED_HEADERS) headers.remove(name);
        }).build();
        return chain.filter(exchange.mutate().request(request).build());
    }

    static boolean ambiguousPath(String path) {
        if (path == null || path.indexOf('%') >= 0 || path.indexOf(';') >= 0
                || path.indexOf('\\') >= 0 || path.contains("//")) return true;
        for (String segment : path.split("/", -1)) {
            if (".".equals(segment) || "..".equals(segment)) return true;
        }
        return false;
    }
}
