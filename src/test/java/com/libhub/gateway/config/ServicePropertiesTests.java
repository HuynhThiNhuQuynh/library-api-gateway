/*
 * ==========================================================
 * SERVICEPROPERTIESTESTS.JAVA - LIBHUB API GATEWAY
 *
 * Vai trò:
 * - Kiểm thử logic xác thực cấu hình microservice.
 * - Kiểm tra các trường hợp URL hợp lệ và không hợp lệ.
 * - Đảm bảo cấu hình sai bị từ chối.
 * - Không cần khởi động Spring Application Context.
 * ==========================================================
 */

package com.libhub.gateway.config;

import java.net.URI;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ServicePropertiesTests {

    // TC06: Chấp nhận địa chỉ sử dụng HTTPS.
    @Test
    @DisplayName("TC06 - Accept valid HTTPS URL")
    void shouldAcceptValidHttpsUrl() {

        URI uri = URI.create("https://user.example.com");

        var endpoint =
                new ServiceProperties.ServiceEndpoint(uri);

        assertEquals(uri, endpoint.baseUrl());
    }

    // TC07: Từ chối khi địa chỉ service bằng null.
    @Test
    @DisplayName("TC07 - Reject null URL")
    void shouldRejectNullUrl() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ServiceProperties.ServiceEndpoint(null)
        );
    }

    // TC08: Chỉ cho phép giao thức HTTP hoặc HTTPS.
    @Test
    @DisplayName("TC08 - Reject unsupported protocol")
    void shouldRejectUnsupportedProtocol() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ServiceProperties.ServiceEndpoint(
                        URI.create("ftp://localhost:5001")
                )
        );
    }

    // TC09: URL phải chứa hostname hoặc địa chỉ IP.
    @Test
    @DisplayName("TC09 - Reject missing hostname")
    void shouldRejectMissingHostname() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ServiceProperties.ServiceEndpoint(
                        URI.create("http:///api/users")
                )
        );
    }

    // TC10: Không cho phép nhúng thông tin đăng nhập vào URL.
    @Test
    @DisplayName("TC10 - Reject embedded credentials")
    void shouldRejectEmbeddedCredentials() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ServiceProperties.ServiceEndpoint(
                        URI.create(
                            "http://demo:example@localhost:5001"
                        )
                )
        );
    }

    // TC11: Port phải nằm trong khoảng từ 1 đến 65535.
    @Test
    @DisplayName("TC11 - Reject invalid port")
    void shouldRejectInvalidPort() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ServiceProperties.ServiceEndpoint(
                        URI.create("http://localhost:70000")
                )
        );
    }

    // TC12: Không cho phép thiếu cấu hình microservice.
    @Test
    @DisplayName("TC12 - Reject missing service configuration")
    void shouldRejectMissingServiceConfiguration() {

        var endpoint =
                new ServiceProperties.ServiceEndpoint(
                        URI.create("http://127.0.0.1:5001")
                );

        assertThrows(
                IllegalArgumentException.class,
                () -> new ServiceProperties(
                        null,
                        endpoint,
                        endpoint,
                        endpoint
                )
        );
    }
}