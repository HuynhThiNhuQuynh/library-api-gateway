/*
 * FILE: AccessTokenVerifier.java
 * Vai trò: xác minh compact JWS bằng Public Key RSA đã tin cậy.
 * Kiểm tra alg, typ, kid, iss, aud, sub, sid, iat, exp, nbf.
 * Không ký JWT, không nạp Private Key, không tin role trong JWT.
 */
package com.libhub.gateway.security;

import com.libhub.gateway.config.GatewaySecurityProperties;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.ResourceLoader;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

import static com.libhub.gateway.config.GatewaySecurityProperties.*;

@Component
final class AccessTokenVerifier {
    private final NimbusJwtDecoder decoder;
    private final Clock clock = Clock.systemUTC();

    AccessTokenVerifier(GatewaySecurityProperties properties, ResourceLoader resourceLoader) {
        try {
            var resource = resourceLoader.getResource(properties.publicKeyLocation());
            String pem;
            try (var input = resource.getInputStream()) {
                byte[] bytes = input.readNBytes(16385);
                if (bytes.length > 16384) throw new IllegalArgumentException();
                pem = new String(bytes, StandardCharsets.US_ASCII).strip();
            }
            String begin = "-----BEGIN PUBLIC KEY-----", end = "-----END PUBLIC KEY-----";
            if (!pem.startsWith(begin) || !pem.endsWith(end)) throw new IllegalArgumentException();
            byte[] der = Base64.getDecoder().decode(
                    pem.substring(begin.length(), pem.length() - end.length()).replaceAll("\\s", ""));
            var key = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
            if (key.getModulus().bitLength() < 2048) throw new IllegalArgumentException();

            // Spring Security thực hiện kiểm tra chữ ký RS256.
            // validateType(false) vì hợp đồng dùng at+jwt; type được kiểm tra rõ bên dưới.
            decoder = NimbusJwtDecoder.withPublicKey(key)
                    .signatureAlgorithm(SignatureAlgorithm.RS256)
                    .validateType(false)
                    .build();
            decoder.setJwtValidator(this::validateTimestampsAndClaims);
        } catch (Exception ex) {
            // Không log PEM, private key, token hoặc exception có dữ liệu nhạy cảm.
            throw new IllegalStateException("Cannot load valid User Service RSA public key");
        }
    }

    VerifiedAccessToken verify(String token) {
        try {
            if (token == null || token.length() > 8192
                    || !token.matches("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")) {
                throw new IllegalArgumentException();
            }

            // Kiểm tra hợp đồng header/raw claims trước khi thư viện chuyển kiểu.
            // Chỉ sử dụng các claim sau khi decode đã xác minh chữ ký.
            var parsed = SignedJWT.parse(token);
            var header = parsed.getHeader();
            if (!parsed.serialize().equals(token)
                    || !JWSAlgorithm.RS256.equals(header.getAlgorithm())
                    || !new JOSEObjectType(TOKEN_TYPE).equals(header.getType())
                    || !KEY_ID.equals(header.getKeyID())
                    || header.getJWK() != null || header.getJWKURL() != null
                    || header.getX509CertURL() != null || header.getX509CertChain() != null
                    || (header.getCriticalParams() != null && !header.getCriticalParams().isEmpty())) {
                throw new IllegalArgumentException();
            }
            var raw = parsed.getPayload().toJSONObject();
            if (!(raw.get("iss") instanceof String)
                    || !(raw.get("sub") instanceof String sub)
                    || !sub.matches("[1-9][0-9]*") || Integer.parseInt(sub) <= 0
                    || !(raw.get("sid") instanceof String sid)
                    || !UUID.fromString(sid).toString().equals(sid)
                    || !(raw.get("aud") instanceof List<?> aud) || !stringList(aud) || aud.isEmpty()
                    || !integer(raw.get("exp")) || !integer(raw.get("iat"))
                    || (raw.containsKey("nbf") && !integer(raw.get("nbf")))) {
                throw new IllegalArgumentException();
            }

            Jwt jwt = decoder.decode(token);
            return new VerifiedAccessToken(jwt.getSubject(), jwt.getClaimAsString("sid"),
                    jwt.getClaimAsString("iss"), List.copyOf(jwt.getAudience()),
                    jwt.getIssuedAt().getEpochSecond(), jwt.getExpiresAt().getEpochSecond());
        } catch (Exception ex) {
            throw new GatewaySecurityException(GatewaySecurityException.Reason.ACCESS_TOKEN_INVALID);
        }
    }

    private OAuth2TokenValidatorResult validateTimestampsAndClaims(Jwt jwt) {
        Instant now = clock.instant();
        Instant issued = jwt.getIssuedAt(), expires = jwt.getExpiresAt(), notBefore = jwt.getNotBefore();
        if (!ISSUER.equals(jwt.getClaimAsString("iss"))
                || jwt.getAudience() == null || !jwt.getAudience().contains(AUDIENCE)
                || issued == null || expires == null || !expires.isAfter(issued)
                || expires.isAfter(issued.plusSeconds(ACCESS_TOKEN_TTL_SECONDS))
                || issued.isAfter(now.plusSeconds(CLOCK_SKEW_SECONDS))
                || !now.isBefore(expires.plusSeconds(CLOCK_SKEW_SECONDS))
                || (notBefore != null && notBefore.isAfter(now.plusSeconds(CLOCK_SKEW_SECONDS)))) {
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        }
        return OAuth2TokenValidatorResult.success();
    }

    static boolean integer(Object value) {
        return value instanceof Integer || value instanceof Long;
    }

    static boolean stringList(List<?> values) {
        return values.stream().allMatch(v -> v instanceof String s && !s.isBlank());
    }

    // Không chứa raw JWT.
    record VerifiedAccessToken(String subject, String sessionId, String issuer,
                               List<String> audience, long issuedAt, long expiresAt) {}
}
