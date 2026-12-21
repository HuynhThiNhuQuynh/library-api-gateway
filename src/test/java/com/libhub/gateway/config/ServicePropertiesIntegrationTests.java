/*
 * ==========================================================
 * SERVICEPROPERTIESINTEGRATIONTESTS.JAVA
 * LIBHUB API GATEWAY
 *
 * Vai trò:
 * - Kiểm tra Spring Boot đọc cấu hình từ YAML.
 * - Kiểm tra ánh xạ cấu hình vào ServiceProperties.
 * - Xác nhận địa chỉ mặc định của 4 microservice.
 * - Kiểm tra khả năng ghi đè thuộc tính cấu hình.
 * - Không cần khởi động các microservice thực tế.
 * ==========================================================
 */

package com.libhub.gateway.config;

import java.net.URI;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import com.libhub.gateway.security.TestSecurityKeys;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import com.libhub.gateway.LibraryApiGatewayApplication;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Chỉ định rõ class khởi động chính để Spring Boot
// có thể tạo Application Context phục vụ kiểm thử.
@SpringBootTest(
    classes = LibraryApiGatewayApplication.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT
)
@ActiveProfiles("local")
class ServicePropertiesIntegrationTests {

    // Context tests không đọc khóa thật hoặc .env ngoài máy lập trình viên.
    @DynamicPropertySource
    static void registerSecurityProperties(DynamicPropertyRegistry registry) {
        TestSecurityKeys.register(registry);
    }


    // Spring Boot tự động inject đối tượng cấu hình.
    @Autowired
    private ServiceProperties properties;

    // TC01: Kiểm tra cấu hình User Service.
    @Test
    @DisplayName("TC01 - Load User Service configuration")
    void shouldLoadUserServiceConfiguration() {

        assertEquals(
                URI.create("http://127.0.0.1:5001"),
                properties.user().baseUrl()
        );
    }

    // TC02: Kiểm tra cấu hình Book Service.
    @Test
    @DisplayName("TC02 - Load Book Service configuration")
    void shouldLoadBookServiceConfiguration() {

        assertEquals(
                URI.create("http://127.0.0.1:3002"),
                properties.book().baseUrl()
        );
    }

    // TC03: Kiểm tra cấu hình Borrow Service.
    @Test
    @DisplayName("TC03 - Load Borrow Service configuration")
    void shouldLoadBorrowServiceConfiguration() {

        assertEquals(
                URI.create("http://127.0.0.1:5003"),
                properties.borrow().baseUrl()
        );
    }

    // TC04: Kiểm tra cấu hình Admin Service.
    @Test
    @DisplayName("TC04 - Load Admin Service configuration")
    void shouldLoadAdminServiceConfiguration() {

        assertEquals(
                URI.create("http://127.0.0.1:4000"),
                properties.admin().baseUrl()
        );
    }

    // TC05: Kiểm tra khả năng ánh xạ cấu hình thay thế.
    @Test
    @DisplayName("TC05 - Bind overridden service URL")
    void shouldBindOverriddenServiceUrl() {

        var source = new MapConfigurationPropertySource(
                Map.of(
                    "libhub.services.user.base-url",
                    "http://127.0.0.1:9001",

                    "libhub.services.book.base-url",
                    "http://127.0.0.1:3002",

                    "libhub.services.borrow.base-url",
                    "http://127.0.0.1:5003",

                    "libhub.services.admin.base-url",
                    "http://127.0.0.1:4000"
                )
        );

        ServiceProperties overridden =
                new Binder(source)
                    .bind(
                        "libhub.services",
                        ServiceProperties.class
                    )
                    .get();

        assertEquals(
                URI.create("http://127.0.0.1:9001"),
                overridden.user().baseUrl()
        );
    }
}