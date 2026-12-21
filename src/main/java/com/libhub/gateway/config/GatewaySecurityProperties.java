/*
 * FILE: GatewaySecurityProperties.java
 * Vai trò: bind cấu hình bảo mật từ biến môi trường.
 * Kiểm tra fail-closed ngay khi khởi động; không in API Key vào log.
 */
package com.libhub.gateway.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("libhub.security")
public record GatewaySecurityProperties(
        String publicKeyLocation,
        String introspectionKey,
        Duration introspectionTimeout
) {
    // Hợp đồng JWT chính thức của User Service; không lấy từ request.
    public static final String ISSUER = "urn:library:user-service";
    public static final String AUDIENCE = "library-api";
    public static final String KEY_ID = "user-access-v1";
    public static final String TOKEN_TYPE = "at+jwt";
    public static final long CLOCK_SKEW_SECONDS = 30;
    public static final long ACCESS_TOKEN_TTL_SECONDS = 3600;

    public GatewaySecurityProperties {
        if (publicKeyLocation == null || publicKeyLocation.isBlank()
                || !(publicKeyLocation.startsWith("file:") || publicKeyLocation.startsWith("classpath:"))) {
            throw new IllegalArgumentException("JWT_PUBLIC_KEY_LOCATION must be a local file: or classpath: resource");
        }
        if (introspectionKey == null || !introspectionKey.matches("[0-9a-fA-F]{64}")) {
            throw new IllegalArgumentException("GATEWAY_TO_USER_KEY must be a 64-character hexadecimal key");
        }
        if (introspectionTimeout == null
                || introspectionTimeout.compareTo(Duration.ofMillis(100)) < 0
                || introspectionTimeout.compareTo(Duration.ofSeconds(10)) > 0) {
            throw new IllegalArgumentException("GATEWAY_INTROSPECTION_TIMEOUT must be between 100ms and 10s");
        }
    }

    // Record thông thường tự in mọi trường; che key để giảm nguy cơ lộ secret.
    @Override
    public String toString() {
        return "GatewaySecurityProperties[introspectionTimeout=" + introspectionTimeout + ", credentials=redacted]";
    }
}
