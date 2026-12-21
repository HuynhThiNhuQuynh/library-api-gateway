/*
 * Vai trò: cấu hình CORS và giới hạn request theo môi trường.
 * Không chứa secret; từ chối cấu hình origin wildcard hoặc không hợp lệ.
 */
package com.libhub.gateway.config;

import java.net.URI;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("libhub.operations")
public record GatewayOperationsProperties(
        List<String> corsAllowedOrigins, int requestsPerMinute,
        int authRequestsPerMinute, int maxTrackedClients) {

    public GatewayOperationsProperties {
        corsAllowedOrigins = corsAllowedOrigins == null ? List.of()
                : corsAllowedOrigins.stream().map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
        for (String origin : corsAllowedOrigins) {
            URI uri = URI.create(origin);
            if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                    || uri.getHost() == null || uri.getUserInfo() != null
                    || !uri.getRawPath().isEmpty() || uri.getRawQuery() != null
                    || uri.getRawFragment() != null || origin.contains("*")) {
                throw new IllegalArgumentException("CORS requires exact http(s) origins without path");
            }
        }
        if (requestsPerMinute < 1 || authRequestsPerMinute < 1
                || authRequestsPerMinute > requestsPerMinute
                || maxTrackedClients < 1 || maxTrackedClients > 100000) {
            throw new IllegalArgumentException("Invalid gateway rate limit configuration");
        }
    }
}
