/*
 * ==========================================================
 * LIBRARYAPIGATEWAYAPPLICATION.JAVA
 *
 * Vai trò:
 * - Điểm khởi động chính của LibHub API Gateway.
 * - Khởi tạo Spring Boot Application Context.
 * - Đăng ký các class ConfigurationProperties.
 * ==========================================================
 */

package com.libhub.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class LibraryApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(
                LibraryApiGatewayApplication.class,
                args
        );
    }
}