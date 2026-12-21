/*
 * Vai trò: trả envelope lỗi thống nhất theo hợp đồng LibHub.
 * Không thay đổi body/status của phản hồi nghiệp vụ từ microservice.
 */
package com.libhub.gateway.security;

import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

final class SecurityErrorResponse {
    private SecurityErrorResponse() {}

    static Mono<Void> write(ServerWebExchange exchange, GatewaySecurityException.Reason reason) {
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatusCode.valueOf(reason.status));
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().setCacheControl("no-store");
        if (reason.status == 401) {
            response.getHeaders().set(HttpHeaders.WWW_AUTHENTICATE,
                    reason == GatewaySecurityException.Reason.AUTHENTICATION_REQUIRED
                            ? "Bearer" : "Bearer error=\"invalid_token\"");
        }

        // Chỉ format hằng số enum do Gateway quản lý, không nội suy request.
        String json = "{\"success\":false,\"messageCode\":\"" + reason.code
                + "\",\"message\":\"" + reason.message + "\",\"data\":null}";
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }
}
