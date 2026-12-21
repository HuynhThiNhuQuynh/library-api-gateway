/*
 * Vai trò: envelope lỗi vận hành do Gateway sinh.
 * Không đưa nội dung exception hoặc URL service vào response.
 */
package com.libhub.gateway.operations;

import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

final class GatewayErrorResponse {
    private GatewayErrorResponse() {}
    static Mono<Void> write(ServerWebExchange exchange, int status, String code, String message) {
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatusCode.valueOf(status));
        response.getHeaders().remove("Content-Length");
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().setCacheControl("no-store");
        // code/message đều là hằng số được kiểm soát, không nội suy input.
        byte[] json = ("{\"success\":false,\"messageCode\":\"" + code
                + "\",\"message\":\"" + message + "\",\"data\":null}").getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(json)));
    }
}
