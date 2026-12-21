/*
 * Vai trò: chuẩn hóa lỗi HTTP phát sinh tại Gateway.
 * Downstream trả HTTP bình thường (kể cả 4xx/5xx): giữ nguyên response.
 * Không retry tự động request nghiệp vụ để tránh ghi dữ liệu trùng.
 */
package com.libhub.gateway.operations;

import io.netty.channel.ConnectTimeoutException;
import io.netty.handler.timeout.ReadTimeoutException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.NoRouteToHostException;
import java.util.concurrent.TimeoutException;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebExceptionHandler;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.PrematureCloseException;

@Component
@Order(-2)
final class GatewayExceptionHandler implements WebExceptionHandler {
    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable error) {
        if (exchange.getResponse().isCommitted()) return Mono.error(error);
        boolean routed = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR) != null;
        if (error instanceof ResponseStatusException ex) {
            int status = ex.getStatusCode().value();
            if (status == 404) return GatewayErrorResponse.write(exchange, 404,
                    "ROUTE_NOT_FOUND", "Không tìm thấy API.");
            if (status == 504 && routed) return timeout(exchange);
            // Giữ header và status của các lỗi framework khác.
            return Mono.error(error);
        }
        if (routed) {
            for (Throwable cause = error; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConnectTimeoutException || cause instanceof ReadTimeoutException
                        || cause instanceof TimeoutException) return timeout(exchange);
                if (cause instanceof ConnectException || cause instanceof NoRouteToHostException
                        || cause instanceof UnknownHostException || cause instanceof PrematureCloseException) {
                    return GatewayErrorResponse.write(exchange, 503, "SERVICE_UNAVAILABLE",
                            "Dịch vụ tạm thời không khả dụng.");
                }
                if (cause.getCause() == cause) break;
            }
        }
        return Mono.error(error);
    }

    private Mono<Void> timeout(ServerWebExchange exchange) {
        return GatewayErrorResponse.write(exchange, 504, "GATEWAY_TIMEOUT",
                "Dịch vụ phản hồi quá thời gian cho phép.");
    }
}
