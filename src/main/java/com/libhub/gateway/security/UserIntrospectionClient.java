/*
 * FILE: UserIntrospectionClient.java
 * Vai trò: gọi User Service theo RFC 7662 / hợp đồng LibHub.
 * Mỗi request bảo vệ kiểm tra phiên và role mới nhất, không cache.
 * Introspection lỗi hoặc không đúng schema: fail-closed 503.
 */
package com.libhub.gateway.security;

import com.libhub.gateway.config.GatewaySecurityProperties;
import com.libhub.gateway.config.ServiceProperties;
import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import static com.libhub.gateway.security.GatewaySecurityException.Reason.*;

@Component
final class UserIntrospectionClient {
    private static final Logger LOG = LoggerFactory.getLogger(UserIntrospectionClient.class);
    private static final Set<String> SUPPORTED_ROLES = Set.of("READER", "LIBRARIAN", "ADMIN");
    private static final ParameterizedTypeReference<Map<String, Object>> JSON = new ParameterizedTypeReference<>() {};
    private final GatewaySecurityProperties properties;
    private final URI endpoint;
    private final WebClient client;

    UserIntrospectionClient(GatewaySecurityProperties properties, ServiceProperties services) {
        this.properties = properties;
        this.endpoint = services.user().baseUrl().resolve("/api/v1/internal/oauth2/introspect");
        // Chỉ gọi origin User được cấu hình; không lấy URL đích từ JWT/headers.
        this.client = WebClient.builder()
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(64 * 1024))
                .build();
    }

    Mono<Set<String>> currentRoles(String token, AccessTokenVerifier.VerifiedAccessToken verified) {
        return client.post()
                .uri(endpoint)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .accept(MediaType.APPLICATION_JSON)
                // Chỉ sử dụng key của chính Gateway, không dùng header client gửi lên.
                .header("X-Internal-Api-Key", properties.introspectionKey())
                .body(BodyInserters.fromFormData("token", token).with("token_type_hint", "access_token"))
                .exchangeToMono(response -> {
                    if (response.statusCode().value() != 200) {
                        LOG.warn("User introspection returned HTTP {}", response.statusCode().value());
                        return response.releaseBody()
                                .then(Mono.<Map<String, Object>>error(new GatewaySecurityException(SERVICE_UNAVAILABLE)));
                    }
                    return response.bodyToMono(JSON);
                })
                .switchIfEmpty(Mono.error(new GatewaySecurityException(SERVICE_UNAVAILABLE)))
                .timeout(properties.introspectionTimeout())
                .map(body -> validateResponse(body, verified))
                // Lỗi mạng, HTTP 401/403 nội bộ, timeout hoặc JSON lỗi đều là lỗi phụ thuộc;
                // không biến thành 401 của người dùng.
                .onErrorMap(ex -> ex instanceof GatewaySecurityException
                        ? ex : new GatewaySecurityException(SERVICE_UNAVAILABLE))
                .doOnError(GatewaySecurityException.class, ex -> {
                    if (ex.reason() == SERVICE_UNAVAILABLE) {
                        LOG.warn("User introspection unavailable or invalid response; request blocked");
                    }
                });
    }

    static Set<String> validateResponse(Map<String, Object> body,
                                       AccessTokenVerifier.VerifiedAccessToken verified) {
        if (Boolean.FALSE.equals(body.get("active"))) {
            throw new GatewaySecurityException(SESSION_INACTIVE);
        }
        if (!Boolean.TRUE.equals(body.get("active"))
                || !verified.subject().equals(body.get("sub"))
                || !verified.sessionId().equals(body.get("sid"))
                || !verified.issuer().equals(body.get("iss"))
                || !"Bearer".equals(body.get("token_type"))
                || !verified.audience().equals(body.get("aud"))
                || !sameInteger(body.get("iat"), verified.issuedAt())
                || !sameInteger(body.get("exp"), verified.expiresAt())
                || !(body.get("roles") instanceof List<?> roles)
                || !AccessTokenVerifier.stringList(roles)) {
            throw new GatewaySecurityException(SERVICE_UNAVAILABLE);
        }

        Set<String> current = new HashSet<>();
        for (Object value : roles) {
            String role = (String) value;
            if (!SUPPORTED_ROLES.contains(role)) {
                throw new GatewaySecurityException(SERVICE_UNAVAILABLE);
            }
            current.add(role);
        }
        return Set.copyOf(current);
    }

    private static boolean sameInteger(Object value, long expected) {
        return AccessTokenVerifier.integer(value) && ((Number) value).longValue() == expected;
    }
}
