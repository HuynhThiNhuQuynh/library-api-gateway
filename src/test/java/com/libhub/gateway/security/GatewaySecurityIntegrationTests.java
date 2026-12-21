/*
 * Vai trò: kiểm thử HTTP thật qua Gateway trên port ngẫu nhiên.
 * Stub HTTP cô lập các service thật: xác nhận route + auth + 503 + fail-closed.
 * RSA, API Key và dữ liệu test đều được sinh trong JVM; không cần DB/service thật.
 */
package com.libhub.gateway.security;

import com.libhub.gateway.LibraryApiGatewayApplication;
import com.libhub.gateway.config.GatewaySecurityProperties;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.interfaces.RSAPrivateKey;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = LibraryApiGatewayApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("local")
class GatewaySecurityIntegrationTests {
    private enum IntrospectionMode { READER, ADMIN, INACTIVE, UNAUTHORIZED, FORBIDDEN, SERVER_ERROR, MALFORMED, MISMATCH, TIMEOUT }

    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool();
    private static final AtomicInteger introspections = new AtomicInteger(), forwards = new AtomicInteger();
    private static volatile IntrospectionMode mode = IntrospectionMode.READER;
    private static volatile String upstreamAuthorization, upstreamPath, upstreamBody, upstreamMethod;
    private static volatile boolean leakedHeader, validIntrospectionForm;
    private static final HttpServer STUB = startStub();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    @LocalServerPort
    private int gatewayPort;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        TestSecurityKeys.register(registry);
        String url = "http://127.0.0.1:" + STUB.getAddress().getPort();
        for (String name : List.of("user", "book", "borrow", "admin")) {
            registry.add("libhub.services." + name + ".base-url", () -> url);
        }
    }

    @BeforeEach
    void reset() {
        introspections.set(0);
        forwards.set(0);
        mode = IntrospectionMode.READER;
        upstreamAuthorization = null;
        upstreamPath = null;
        upstreamMethod = null;
        upstreamBody = null;
        leakedHeader = false;
        validIntrospectionForm = false;
    }

    @AfterAll
    static void stopStub() {
        STUB.stop(0);
        EXECUTOR.shutdownNow();
    }

    @Test
    void publicLoginAndRefreshSkipIntrospectionAndPreserveJson() throws Exception {
        var login = post("/api/v1/auth/login", "{\"identifier\":\"test\",\"password\":\"fixture\"}", null);
        assertEquals(200, login.statusCode());
        assertEquals("POST", upstreamMethod);
        assertEquals("/api/v1/auth/login", upstreamPath);
        assertEquals("{\"identifier\":\"test\",\"password\":\"fixture\"}", upstreamBody);
        assertEquals(0, introspections.get());

        var refresh = post("/api/v1/auth/refresh", "{\"refreshToken\":\"fixture\"}", "Bearer stale");
        assertEquals(200, refresh.statusCode());
        assertEquals(0, introspections.get());
        assertFalse(leakedHeader);
    }

    @Test
    void unknownInternalRouteAndWrongMethodStill404() throws Exception {
        assertEquals(404, post("/api/v1/internal/oauth2/introspect", "{}", null).statusCode());
        assertEquals(404, get("/api/v1/auth/login", null).statusCode());
        assertEquals(404, get("/api/v1/books/statistics", null).statusCode());
        assertEquals(404, get("/api/v1/users/abc/borrows", null).statusCode());
        assertEquals(0, introspections.get());
        assertEquals(0, forwards.get());
    }

    @Test
    void protectedRouteWithoutTokenIsRejectedAtGateway() throws Exception {
        var response = get("/api/v1/users/me", null);
        assertEquals(401, response.statusCode());
        assertTrue(response.body().contains("AUTHENTICATION_REQUIRED"));
        assertTrue(response.headers().firstValue("WWW-Authenticate").isPresent());
        assertEquals(0, introspections.get());
        assertEquals(0, forwards.get());
    }

    @Test
    void validTokenForwardsOriginalAuthorizationQueryAndStripsSpoofedHeaders() throws Exception {
        String token = token();
        var response = get("/api/v1/borrows/me?page=1&limit=5", "Bearer " + token);
        assertEquals(200, response.statusCode());
        assertEquals("Bearer " + token, upstreamAuthorization);
        assertEquals("/api/v1/borrows/me?page=1&limit=5", upstreamPath);
        assertEquals(1, introspections.get());
        assertEquals(1, forwards.get());
        assertFalse(leakedHeader);
        assertTrue(validIntrospectionForm);
    }

    @Test
    void rolesComeFromIntrospectionNotJwtAndAreRecheckedEachRequest() throws Exception {
        // JWT có role ADMIN giả lập nhưng introspection trả READER: không được Admin.
        String token = token();
        assertEquals(403, get("/api/v1/admin/packages", "Bearer " + token).statusCode());
        assertEquals(0, forwards.get());
        mode = IntrospectionMode.ADMIN;
        assertEquals(200, get("/api/v1/admin/packages", "Bearer " + token).statusCode());
        assertEquals(2, introspections.get());
        assertEquals(1, forwards.get());

        // Mô phỏng thu hồi phiên ngay sau request thành công: không cache active.
        mode = IntrospectionMode.INACTIVE;
        var inactive = get("/api/v1/admin/packages", "Bearer " + token);
        assertEquals(401, inactive.statusCode());
        assertTrue(inactive.body().contains("SESSION_INACTIVE"));
        assertEquals(3, introspections.get());
        assertEquals(1, forwards.get());
    }

    @Test
    void rejectsWrongSignatureKidTypeAudienceExpiredOrInvalidClaimTypeBeforeIntrospection() throws Exception {
        long now = Instant.now().getEpochSecond();
        KeyPair another = TestSecurityKeys.generateKeyPair();
        Map<String, Object> badAudience = claims(now);
        badAudience.put("aud", List.of("different-api"));
        Map<String, Object> badSubject = claims(now);
        badSubject.put("sub", 1);
        Map<String, Object> badTtl = claims(now);
        badTtl.put("exp", now + 3601);
        List<String> invalid = List.of(
                sign(another, "user-access-v1", "at+jwt", claims(now)),
                sign(TestSecurityKeys.RSA, "wrong-kid", "at+jwt", claims(now)),
                sign(TestSecurityKeys.RSA, "user-access-v1", "JWT", claims(now)),
                sign(TestSecurityKeys.RSA, "user-access-v1", "at+jwt", badAudience),
                sign(TestSecurityKeys.RSA, "user-access-v1", "at+jwt", badSubject),
                sign(TestSecurityKeys.RSA, "user-access-v1", "at+jwt", badTtl),
                sign(TestSecurityKeys.RSA, "user-access-v1", "at+jwt", claims(now - 3700)),
                "a.b.c");
        for (String invalidToken : invalid) {
            assertEquals(401, get("/api/v1/users/me", "Bearer " + invalidToken).statusCode());
        }
        assertEquals(0, introspections.get());
        assertEquals(0, forwards.get());
    }

    @Test
    void dependencyErrorsAndIdentityMismatchBecome503WithoutForwarding() throws Exception {
        String token = token();
        for (IntrospectionMode failure : List.of(IntrospectionMode.UNAUTHORIZED, IntrospectionMode.FORBIDDEN,
                IntrospectionMode.SERVER_ERROR, IntrospectionMode.MALFORMED, IntrospectionMode.MISMATCH,
                IntrospectionMode.TIMEOUT)) {
            mode = failure;
            var response = get("/api/v1/users/me", "Bearer " + token);
            assertEquals(503, response.statusCode(), failure.name());
            assertTrue(response.body().contains("SERVICE_UNAVAILABLE"));
        }
        assertEquals(6, introspections.get());
        assertEquals(0, forwards.get());
    }

    @Test
    void authenticatedUserCanAccessProfileWithReaderRoleAndPublicBooksNeedNoToken() throws Exception {
        assertEquals(200, get("/api/v1/books?page=1&limit=5", null).statusCode());
        assertEquals(0, introspections.get());
        assertEquals(200, get("/api/v1/users/me", "Bearer " + token()).statusCode());
        assertEquals(1, introspections.get());
        assertEquals(2, forwards.get());
    }

    @Test
    void ambiguousEncodedPathIsRejectedBeforeRouting() throws Exception {
        assertEquals(400, get("/api/v1/books/%73tatistics", null).statusCode());
        assertEquals(0, forwards.get());
        assertEquals(0, introspections.get());
    }

    private HttpResponse<String> get(String path, String authorization) throws Exception {
        return request("GET", path, "", authorization);
    }

    private HttpResponse<String> post(String path, String body, String authorization) throws Exception {
        return request("POST", path, body, authorization);
    }

    private HttpResponse<String> request(String method, String path, String body, String authorization) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + gatewayPort + path))
                .timeout(Duration.ofSeconds(8))
                .header("X-Internal-Api-Key", "client-spoof")
                .header("X-Internal-Service-Token", "client-spoof")
                .header("X-Admin-Access-Token", "client-spoof")
                .header("X-User-Id", "999")
                .header("X-User-Role", "ADMIN");
        if (authorization != null) builder.header("Authorization", authorization);
        if ("POST".equals(method)) {
            builder.header("Content-Type", "application/json");
            builder.POST(HttpRequest.BodyPublishers.ofString(body));
        } else {
            builder.GET();
        }
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String token() throws Exception {
        return sign(TestSecurityKeys.RSA, "user-access-v1", "at+jwt", claims(Instant.now().getEpochSecond()));
    }

    private static Map<String, Object> claims(long issued) {
        return new HashMap<>(Map.of("iss", GatewaySecurityProperties.ISSUER,
                "aud", List.of(GatewaySecurityProperties.AUDIENCE),
                "sub", "1", "sid", UUID.randomUUID().toString(),
                "iat", issued, "exp", issued + 3600, "roles", List.of("ADMIN")));
    }

    private static String sign(KeyPair key, String kid, String type, Map<String, Object> claims) throws Exception {
        // JWSObject + Payload(Map) giữ aud là mảng đúng hợp đồng User.
        var header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .keyID(kid).type(new JOSEObjectType(type)).build();
        var jwt = new JWSObject(header, new Payload(claims));
        jwt.sign(new RSASSASigner((RSAPrivateKey) key.getPrivate()));
        return jwt.serialize();
    }

    private static HttpServer startStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(EXECUTOR);
            server.createContext("/", GatewaySecurityIntegrationTests::handle);
            server.start();
            return server;
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot start test HTTP stub", ex);
        }
    }

    private static void handle(HttpExchange exchange) throws IOException {
        try {
            if (exchange.getRequestURI().getPath().equals("/api/v1/internal/oauth2/introspect")) {
                handleIntrospection(exchange);
            } else {
                forwards.incrementAndGet();
                upstreamPath = exchange.getRequestURI().toString();
                upstreamMethod = exchange.getRequestMethod();
                upstreamBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                upstreamAuthorization = exchange.getRequestHeaders().getFirst("Authorization");
                leakedHeader = List.of("X-Internal-Api-Key", "X-Internal-Service-Token",
                                "X-Admin-Access-Token", "X-User-Id", "X-User-Role")
                        .stream().anyMatch(name -> exchange.getRequestHeaders().containsKey(name));
                reply(exchange, 200, "{\"success\":true}");
            }
        } finally {
            exchange.close();
        }
    }

    private static void handleIntrospection(HttpExchange exchange) throws IOException {
        introspections.incrementAndGet();
        IntrospectionMode current = mode;
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> form = new HashMap<>();
        for (String pair : body.split("&")) {
            String[] fields = pair.split("=", 2);
            if (fields.length == 2) {
                form.put(URLDecoder.decode(fields[0], StandardCharsets.UTF_8),
                        URLDecoder.decode(fields[1], StandardCharsets.UTF_8));
            }
        }
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        validIntrospectionForm = "POST".equals(exchange.getRequestMethod())
                && contentType != null && contentType.startsWith("application/x-www-form-urlencoded")
                && TestSecurityKeys.INTERNAL_KEY.equals(exchange.getRequestHeaders().getFirst("X-Internal-Api-Key"))
                && exchange.getRequestHeaders().getFirst("Authorization") == null
                && "access_token".equals(form.get("token_type_hint")) && form.size() == 2
                && form.containsKey("token");
        if (!validIntrospectionForm) {
            reply(exchange, 401, "{\"error\":\"invalid_client\"}");
            return;
        }
        switch (current) {
            case INACTIVE -> reply(exchange, 200, "{\"active\":false}");
            case UNAUTHORIZED -> reply(exchange, 401, "{\"error\":\"invalid_client\"}");
            case FORBIDDEN -> reply(exchange, 403, "{\"error\":\"insufficient_scope\"}");
            case SERVER_ERROR -> reply(exchange, 503, "{}");
            case MALFORMED -> reply(exchange, 200, "{\"active\":\"true\"}");
            case TIMEOUT -> {
                try { Thread.sleep(3500); } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
                reply(exchange, 503, "{}");
            }
            default -> {
                try {
                    var jwt = SignedJWT.parse(form.get("token")).getJWTClaimsSet();
                    String subject = current == IntrospectionMode.MISMATCH ? "2" : jwt.getSubject();
                    String role = current == IntrospectionMode.ADMIN ? "ADMIN" : "READER";
                    String json = "{\"active\":true,\"sub\":\"" + subject
                            + "\",\"sid\":\"" + jwt.getStringClaim("sid")
                            + "\",\"iss\":\"" + GatewaySecurityProperties.ISSUER
                            + "\",\"aud\":[\"library-api\"],\"token_type\":\"Bearer\",\"iat\":"
                            + jwt.getIssueTime().toInstant().getEpochSecond() + ",\"exp\":"
                            + jwt.getExpirationTime().toInstant().getEpochSecond()
                            + ",\"roles\":[\"" + role + "\"]}";
                    reply(exchange, 200, json);
                } catch (Exception ex) {
                    reply(exchange, 400, "{}");
                }
            }
        }
    }

    private static void reply(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }
}
