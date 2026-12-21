/*
 * Vai trò: Gateway là nơi điều phối CORS cho trình duyệt.
 * OPTIONS preflight được xử lý trước route/auth, không gọi service.
 * Preflight thành công không cấp quyền truy cập vào endpoint thật.
 */
package com.libhub.gateway.operations;

import com.libhub.gateway.config.GatewayOperationsProperties;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
class GatewayCorsConfig {
    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE + 2)
    CorsWebFilter gatewayCorsFilter(GatewayOperationsProperties properties) {
        var config = new CorsConfiguration();
        config.setAllowedOrigins(properties.corsAllowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-Request-Id"));
        config.setExposedHeaders(List.of("X-Request-Id", "Retry-After", "WWW-Authenticate"));
        // JWT Bearer; không cho phép browser gửi cookie cross-origin.
        config.setAllowCredentials(false);
        config.setMaxAge(600L);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/v1/**", config);
        return new CorsWebFilter(source);
    }
}
