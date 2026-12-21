/*
 * Vai trò: tự động kiểm thử CORS, tracing, rate limit, timeout và lỗi upstream.
 * Sử dụng HTTP stub + public key test, không đụng DB hay dịch vụ thật.
 */
package com.libhub.gateway.operations;

import com.libhub.gateway.LibraryApiGatewayApplication;
import com.libhub.gateway.security.TestSecurityKeys;
import com.libhub.gateway.config.GatewayOperationsProperties;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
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
class GatewayOperationsIntegrationTests {
    private static final String ORIGIN = "http://localhost:5173";
    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool();
    private static final AtomicInteger CALLS = new AtomicInteger();
    private static final HttpServer STUB = startStub();
    // Chọn một cổng ngẫu nhiên, đóng socket để mô phỏng service chưa chạy.
    private static final int OFFLINE_PORT = unusedPort();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3)).build();

    @LocalServerPort private int port;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        TestSecurityKeys.register(registry);
        registry.add("libhub.services.book.base-url", () -> "http://127.0.0.1:" + STUB.getAddress().getPort());
        registry.add("libhub.services.user.base-url", () -> "http://127.0.0.1:" + OFFLINE_PORT);
        registry.add("libhub.operations.cors-allowed-origins", () -> ORIGIN);
        registry.add("libhub.operations.requests-per-minute", () -> 100);
        registry.add("libhub.operations.auth-requests-per-minute", () -> 2);
        registry.add("spring.cloud.gateway.server.webflux.httpclient.response-timeout", () -> "1s");
    }

    @AfterAll static void shutdown() {
        STUB.stop(0);
        EXECUTOR.shutdownNow();
    }

    @Test void corsAndRequestIdAreOwnedByGateway() throws Exception {
        var response = send("GET", "/api/v1/books", "Origin", ORIGIN, "X-Request-Id", "forged");
        assertEquals(200, response.statusCode());
        assertEquals(List.of(ORIGIN), response.headers().allValues("Access-Control-Allow-Origin"));
        String id = response.headers().firstValue("X-Request-Id").orElseThrow();
        assertDoesNotThrow(() -> UUID.fromString(id));
        assertEquals(id, response.body());
        assertNotEquals("forged", id);
        assertNotEquals("fake-upstream", id);
    }

    @Test void preflightDoesNotRequireTokenAndUnapprovedOriginRejected() throws Exception {
        int initial = CALLS.get();
        var preflight = send("OPTIONS", "/api/v1/users/me", "Origin", ORIGIN,
                "Access-Control-Request-Method", "GET", "Access-Control-Request-Headers", "Authorization");
        assertEquals(200, preflight.statusCode());
        assertEquals(ORIGIN, preflight.headers().firstValue("Access-Control-Allow-Origin").orElseThrow());
        assertEquals(403, send("GET", "/api/v1/books", "Origin", "https://not-approved.invalid").statusCode());
        assertEquals(initial, CALLS.get());
        var unauthorized = send("GET", "/api/v1/users/me", "Origin", ORIGIN);
        assertEquals(401, unauthorized.statusCode());
        assertEquals(ORIGIN, unauthorized.headers().firstValue("Access-Control-Allow-Origin").orElseThrow());
    }

    @Test void slowServiceReturns504AndDownstreamBusinessStatusIsPreserved() throws Exception {
        var slow = send("GET", "/api/v1/books/2");
        assertEquals(504, slow.statusCode());
        assertTrue(slow.body().contains("GATEWAY_TIMEOUT"));
        var business = send("GET", "/api/v1/books/3");
        assertEquals(418, business.statusCode());
        assertEquals("business-error", business.body());
    }

    @Test void offlineServiceReturns503ThenRateLimitRejectsFurtherAuthCalls() throws Exception {
        for (int i = 0; i < 2; i++) {
            var offline = send("POST", "/api/v1/auth/login");
            assertEquals(503, offline.statusCode());
            assertTrue(offline.body().contains("SERVICE_UNAVAILABLE"));
        }
        var limited = send("POST", "/api/v1/auth/login", "X-Forwarded-For", "192.0.2.1");
        assertEquals(429, limited.statusCode());
        assertTrue(limited.body().contains("RATE_LIMIT_EXCEEDED"));
        assertTrue(Integer.parseInt(limited.headers().firstValue("Retry-After").orElseThrow()) > 0);
    }

    @Test void unknownRouteRemains404WithGatewayEnvelope() throws Exception {
        var response = send("POST", "/api/v1/internal/oauth2/introspect");
        assertEquals(404, response.statusCode());
        assertTrue(response.body().contains("ROUTE_NOT_FOUND"));
    }

    @Test void wildcardCorsConfigurationRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new GatewayOperationsProperties(List.of("*"), 240, 30, 4096));
    }

    private HttpResponse<String> send(String method, String path, String... headers) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(6))
                .method(method, HttpRequest.BodyPublishers.noBody());
        if (headers.length != 0) builder.headers(headers);
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static int unusedPort() {
        try (var socket = new ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))) {
            return socket.getLocalPort();
        } catch (IOException ex) { throw new IllegalStateException(ex); }
    }

    private static HttpServer startStub() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(EXECUTOR);
            server.createContext("/", exchange -> {
                CALLS.incrementAndGet();
                try {
                    String path = exchange.getRequestURI().getPath();
                    if (path.equals("/api/v1/books/2")) {
                        try { Thread.sleep(2500); }
                        catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
                    }
                    boolean business = path.equals("/api/v1/books/3");
                    String body = business ? "business-error" : exchange.getRequestHeaders().getFirst("X-Request-Id");
                    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "text/plain");
                    exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
                    exchange.getResponseHeaders().set("X-Request-Id", "fake-upstream");
                    exchange.sendResponseHeaders(business ? 418 : 200, bytes.length);
                    exchange.getResponseBody().write(bytes);
                } finally { exchange.close(); }
            });
            server.start();
            return server;
        } catch (IOException ex) { throw new IllegalStateException(ex); }
    }
}
