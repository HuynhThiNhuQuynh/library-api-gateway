/*
 * Vai trò: kiểm thử các quyết định fail-closed, header, role, config và
 * đối chiếu schema introspection. Không gọi mạng hay CSDL.
 */
package com.libhub.gateway.security;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.libhub.gateway.config.GatewaySecurityProperties;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.libhub.gateway.security.GatewaySecurityException.Reason.*;

class GatewaySecurityUnitTests {
    @Test
    void missingOrUnknownPolicyFailsClosed() {
        assertEquals(SERVICE_UNAVAILABLE, assertThrows(GatewaySecurityException.class,
                () -> AccessPolicy.fromMetadata(null)).reason());
        assertEquals(SERVICE_UNAVAILABLE, assertThrows(GatewaySecurityException.class,
                () -> AccessPolicy.fromMetadata("ANY")).reason());
    }

    @Test
    void currentRolesAreNotHierarchical() {
        assertTrue(AccessPolicy.AUTHENTICATED.allows(Set.of()));
        assertTrue(AccessPolicy.ADMIN.allows(Set.of("ADMIN")));
        assertFalse(AccessPolicy.ADMIN.allows(Set.of("READER")));
        assertFalse(AccessPolicy.READER.allows(Set.of("ADMIN")));
        assertTrue(AccessPolicy.LIBRARIAN_OR_ADMIN.allows(Set.of("LIBRARIAN")));
        assertTrue(AccessPolicy.READER_OR_LIBRARIAN_OR_ADMIN.allows(Set.of("READER")));
        assertFalse(AccessPolicy.READER_OR_LIBRARIAN.allows(Set.of()));
    }

    @Test
    void bearerHeaderRequiresExactlyOneCompactToken() {
        assertEquals("a.b.c", GatewayAuthorizationFilter.bearer(List.of("Bearer a.b.c")));
        assertEquals("a.b.c", GatewayAuthorizationFilter.bearer(List.of("bearer a.b.c")));
        assertEquals(AUTHENTICATION_REQUIRED, assertThrows(GatewaySecurityException.class,
                () -> GatewayAuthorizationFilter.bearer(null)).reason());

        for (List<String> headers : List.of(List.of("Basic abc"), List.of("Bearer  a.b.c"),
                List.of("Bearer a.b.c "), List.of("Bearer a.b.c,Bearer d.e.f"),
                List.of("Bearer a.b.c", "Bearer d.e.f"))) {
            assertEquals(ACCESS_TOKEN_INVALID, assertThrows(GatewaySecurityException.class,
                    () -> GatewayAuthorizationFilter.bearer(headers)).reason());
        }
    }

    @Test
    void ambiguousPathsAreRejectedWithoutChangingCanonicalPaths() {
        for (String path : List.of("/api/v1/books/%2f", "/api/v1/books;foo=bar",
                "/api/v1//books", "/api/v1/./books", "/api/v1/../books", "/api/v1\\books")) {
            assertTrue(ClientRequestBoundaryFilter.ambiguousPath(path), path);
        }
        assertFalse(ClientRequestBoundaryFilter.ambiguousPath("/api/v1/books/9"));
        assertFalse(ClientRequestBoundaryFilter.ambiguousPath("/api/v1/admin/packages/FREE"));
    }

    @Test
    void failsStartupForMissingOrMalformedKey() {
        for (String key : List.of("", "sample", "x".repeat(64))) {
            assertThrows(IllegalArgumentException.class, () ->
                    new GatewaySecurityProperties("file:./test.pem", key, Duration.ofSeconds(3)));
        }
        assertThrows(IllegalArgumentException.class, () ->
                new GatewaySecurityProperties("https://untrusted.invalid/key.pem", "a".repeat(64), Duration.ofSeconds(3)));
        assertThrows(IllegalArgumentException.class, () ->
                new GatewaySecurityProperties("file:./test.pem", "a".repeat(64), Duration.ZERO));
        var valid = new GatewaySecurityProperties("file:./test.pem", "a".repeat(64), Duration.ofSeconds(3));
        assertFalse(valid.toString().contains("a".repeat(64)));
    }

    private static final AccessTokenVerifier.VerifiedAccessToken VERIFIED =
            new AccessTokenVerifier.VerifiedAccessToken("1", "123e4567-e89b-12d3-a456-426614174000",
                    GatewaySecurityProperties.ISSUER, List.of("library-api"), 1000, 4600);

    private static Map<String, Object> activeResponse() {
        return new HashMap<>(Map.of("active", true, "sub", VERIFIED.subject(), "sid", VERIFIED.sessionId(),
                "iss", VERIFIED.issuer(), "aud", VERIFIED.audience(), "iat", 1000L, "exp", 4600,
                "token_type", "Bearer", "roles", List.of("READER")));
    }

    @Test
    void validatesActiveAndInactiveIntrospectionSchema() {
        assertEquals(Set.of("READER"), UserIntrospectionClient.validateResponse(activeResponse(), VERIFIED));
        var emptyRoles = activeResponse();
        emptyRoles.put("roles", List.of());
        assertEquals(Set.of(), UserIntrospectionClient.validateResponse(emptyRoles, VERIFIED));

        assertEquals(SESSION_INACTIVE, assertThrows(GatewaySecurityException.class,
                () -> UserIntrospectionClient.validateResponse(Map.of("active", false), VERIFIED)).reason());
    }

    @Test
    void rejectsMismatchedIdentityAndMalformedIntrospectionPayload() {
        for (String key : List.of("sub", "sid", "iss", "aud", "iat", "exp", "token_type", "roles", "active")) {
            var malformed = activeResponse();
            malformed.put(key, "invalid");
            assertEquals(SERVICE_UNAVAILABLE, assertThrows(GatewaySecurityException.class,
                    () -> UserIntrospectionClient.validateResponse(malformed, VERIFIED)).reason(), key);
        }

        var unknownRole = activeResponse();
        unknownRole.put("roles", List.of("SUPER_ADMIN"));
        assertEquals(SERVICE_UNAVAILABLE, assertThrows(GatewaySecurityException.class,
                () -> UserIntrospectionClient.validateResponse(unknownRole, VERIFIED)).reason());
    }
}
