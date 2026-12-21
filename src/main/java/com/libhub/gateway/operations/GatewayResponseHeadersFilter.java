/*
 * Vai trò: bỏ CORS và request ID do backend trả về.
 * Giữ duy nhất chính sách CORS và ID do Gateway quản lý.
 */
package com.libhub.gateway.operations;

import java.util.Locale;
import org.springframework.cloud.gateway.filter.headers.HttpHeadersFilter;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

@Component
final class GatewayResponseHeadersFilter implements HttpHeadersFilter {
    @Override
    public boolean supports(Type type) {
        return type == Type.RESPONSE;
    }

    @Override
    public HttpHeaders filter(HttpHeaders input, ServerWebExchange exchange) {
        var result = new HttpHeaders();
        input.forEach((name, values) -> {
            String lower = name.toLowerCase(Locale.ROOT);
            if (!lower.startsWith("access-control-") && !lower.equals("x-request-id")) {
                result.addAll(name, values);
            }
        });
        return result;
    }
}
