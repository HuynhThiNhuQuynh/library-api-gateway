/*
 * ==========================================================
 * SERVICEPROPERTIES.JAVA - LIBHUB API GATEWAY
 *
 * Vai trò:
 * - Ánh xạ nhóm cấu hình libhub.services từ file YAML.
 * - Lưu địa chỉ của 4 microservice trong hệ thống.
 * - Cung cấp cấu hình cho Routing và Service Client.
 * - Kiểm tra tính hợp lệ của địa chỉ khi khởi động.
 * ==========================================================
 */

package com.libhub.gateway.config;

import java.net.URI;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "libhub.services")
public record ServiceProperties(

        ServiceEndpoint user,
        ServiceEndpoint book,
        ServiceEndpoint borrow,
        ServiceEndpoint admin

) {

    // Kiểm tra cả 4 service đều được khai báo.
    public ServiceProperties {
        requireService("user", user);
        requireService("book", book);
        requireService("borrow", borrow);
        requireService("admin", admin);
    }

    // Kiểm tra cấu hình của từng service.
    private static void requireService(
            String name,
            ServiceEndpoint endpoint
    ) {
        if (endpoint == null) {
            throw new IllegalArgumentException(
                    "Missing configuration for service: " + name
            );
        }
    }

    /*
     * Đại diện cho cấu hình địa chỉ của một microservice.
     */
    public record ServiceEndpoint(URI baseUrl) {

        // Kiểm tra địa chỉ ngay khi đối tượng được tạo.
        public ServiceEndpoint {

            if (baseUrl == null) {
                throw new IllegalArgumentException(
                        "Service base URL must not be null"
                );
            }

            String scheme = baseUrl.getScheme();

            // Chỉ chấp nhận giao thức HTTP hoặc HTTPS.
            if (!"http".equalsIgnoreCase(scheme)
                    && !"https".equalsIgnoreCase(scheme)) {

                throw new IllegalArgumentException(
                        "Service URL must use HTTP or HTTPS"
                );
            }

            // Địa chỉ phải có hostname hoặc IP hợp lệ.
            if (baseUrl.getHost() == null) {
                throw new IllegalArgumentException(
                        "Service URL must contain a valid host"
                );
            }

            // Không cho phép nhúng thông tin đăng nhập vào URL.
            if (baseUrl.getUserInfo() != null) {
                throw new IllegalArgumentException(
                        "Service URL must not contain credentials"
                );
            }

            // Kiểm tra phạm vi port nếu được khai báo.
            int port = baseUrl.getPort();

            if (port != -1 && (port < 1 || port > 65535)) {
                throw new IllegalArgumentException(
                        "Service URL contains an invalid port"
                );
            }
        }
    }
}