/*
 * ==========================================================
 * GATEWAYROUTECONFIG.JAVA - LIBHUB API GATEWAY
 *
 * Vai trò:
 * - Định tuyến 74 API hướng client đến 4 microservice.
 * - Sử dụng địa chỉ từ ServiceProperties, không hardcode host/port.
 * - Chỉ chuyển tiếp tổ hợp HTTP Method + Path đã được cho phép.
 * - Giữ nguyên method, path, query, body và Authorization của client.
 * - Loại bỏ các header xác thực nội bộ khỏi request client.
 *
 * Lưu ý:
 * - accessPolicy được GatewayAuthorizationFilter thực thi sau khi match route.
 * - Không định tuyến API nội bộ, alias /api, Swagger hay VNPAY IPN.
 * - Môi trường Local/LAN phục vụ phát triển; triển khai thật cần TLS và cách ly backend.
 * ==========================================================
 */

package com.libhub.gateway.config;

import java.net.URI;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;

@Configuration(proxyBeanMethods = false)
public class GatewayRouteConfig {

    // Tiền tố API chính thức, được giữ nguyên khi chuyển tiếp.
    private static final String API = "/api/v1";

    // ID dạng số: ngăn tên endpoint như "statistics" bị hiểu là ID sách.
    // Các điều kiện về miền giá trị ID vẫn do microservice kiểm tra.
    private static final String ID = "/{id:[0-9]+}";
    private static final String USER_ID = "/{userId:[0-9]+}";

    @Bean
    public RouteLocator libHubRoutes(
            RouteLocatorBuilder builder,
            ServiceProperties properties
    ) {
        var routes = builder.routes();

        // Địa chỉ được bind từ application-local.yml/application-lan.yml.
        URI user = properties.user().baseUrl();
        URI book = properties.book().baseUrl();
        URI borrow = properties.borrow().baseUrl();
        URI admin = properties.admin().baseUrl();

        // ===================================================
        // 1. USER & WALLET SERVICE - 22 API
        // ===================================================

        // Đăng nhập, đăng ký, OTP, OAuth, refresh và logout.
        add(routes, "user-auth-post", user, HttpMethod.POST, "PUBLIC",
                "/auth/login",
                "/auth/register",
                "/auth/register/request-code",
                "/auth/refresh",
                "/auth/logout",
                "/auth/google",
                "/auth/google/register",
                "/auth/forgot-password/request-code",
                "/auth/reset-password");

        // Hồ sơ, phiên đăng nhập, ví và thông tin giao dịch.
        add(routes, "user-profile-get", user, HttpMethod.GET, "AUTHENTICATED",
                "/users/me",
                "/users/me/sessions",
                "/users/me/wallet/transactions",
                "/users/me/wallet/top-ups/{topUpId}",
                "/users/me/membership/purchases/{purchaseId}");

        add(routes, "user-profile-patch", user, HttpMethod.PATCH, "AUTHENTICATED",
                "/users/me");

        add(routes, "user-password-put", user, HttpMethod.PUT, "AUTHENTICATED",
                "/users/me/password");

        add(routes, "user-profile-post", user, HttpMethod.POST, "AUTHENTICATED",
                "/users/me/password/request-code",
                "/users/me/password/set",
                "/users/me/sessions/revoke-others",
                "/users/me/wallet/top-ups");

        add(routes, "user-session-delete", user, HttpMethod.DELETE, "AUTHENTICATED",
                "/users/me/sessions/{sessionId}");

        add(routes, "user-membership-post", user, HttpMethod.POST, "READER",
                "/users/me/membership/purchases");

        // ===================================================
        // 2. BOOK & E-READING SERVICE - 29 API
        // ===================================================

        // Các API xem thông tin được công khai.
        add(routes, "book-public-get", book, HttpMethod.GET, "PUBLIC",
                "/books",
                "/books" + ID,
                "/books" + ID + "/reviews",
                "/categories",
                "/authors",
                "/publishers");

        // Các API đọc ebook và lịch sử đọc dành cho độc giả.
        add(routes, "book-reading-get", book, HttpMethod.GET, "READER",
                "/books" + ID + "/ebook/read",
                "/books" + ID + "/ebook/progress",
                "/me/reading-history");

        add(routes, "book-review-post", book, HttpMethod.POST, "READER",
                "/books" + ID + "/reviews");

        add(routes, "book-progress-put", book, HttpMethod.PUT, "READER",
                "/books" + ID + "/ebook/progress");

        // Quản lý sách, kho, danh mục và kiểm duyệt đánh giá.
        // LIBRARIAN_OR_ADMIN biểu thị một trong hai vai trò.
        add(routes, "book-staff-get", book, HttpMethod.GET, "LIBRARIAN_OR_ADMIN",
                "/books" + ID + "/inventory-logs",
                "/books" + ID + "/reviews/moderation");

        add(routes, "book-staff-post", book, HttpMethod.POST, "LIBRARIAN_OR_ADMIN",
                "/books",
                "/books" + ID + "/restock",
                "/categories",
                "/authors",
                "/publishers");

        add(routes, "book-staff-put", book, HttpMethod.PUT, "LIBRARIAN_OR_ADMIN",
                "/books" + ID,
                "/books" + ID + "/ebook",
                "/categories" + ID,
                "/authors" + ID,
                "/publishers" + ID);

        add(routes, "book-staff-delete", book, HttpMethod.DELETE, "LIBRARIAN_OR_ADMIN",
                "/books" + ID,
                "/books" + ID + "/ebook",
                "/categories" + ID,
                "/authors" + ID,
                "/publishers" + ID);

        add(routes, "book-review-hide-patch", book, HttpMethod.PATCH, "LIBRARIAN_OR_ADMIN",
                "/books" + ID + "/review/{reviewId:[0-9]+}/hide");

        // Không khai báo reserve-stock, release-stock, stock hoặc statistics.
        // Các API này không thuộc danh sách API hướng client đã chốt.

        // ===================================================
        // 3. BORROW & RETURN SERVICE - 9 API
        // ===================================================

        add(routes, "borrow-create-post", borrow, HttpMethod.POST, "READER",
                "/borrows");

        add(routes, "borrow-staff-get", borrow, HttpMethod.GET, "LIBRARIAN_OR_ADMIN",
                "/borrows",
                "/borrows/overdue");

        add(routes, "borrow-my-history-get", borrow, HttpMethod.GET, "READER",
                "/borrows/me");

        add(routes, "borrow-detail-get", borrow, HttpMethod.GET, "READER_OR_LIBRARIAN",
                "/borrows" + ID);

        add(routes, "borrow-lifecycle-put", borrow, HttpMethod.PUT, "LIBRARIAN",
                "/borrows" + ID + "/approve",
                "/borrows" + ID + "/reject",
                "/borrows" + ID + "/return");

        // Quan trọng: dù bắt đầu bằng /users, đây là API của Borrow.
        // Quyền sở hữu lịch sử vẫn được kiểm tra ở Borrow Service.
        add(routes, "borrow-user-history-get", borrow, HttpMethod.GET,
                "READER_OR_LIBRARIAN_OR_ADMIN",
                "/users" + USER_ID + "/borrows");

        // ===================================================
        // 4. SYSTEM ADMIN SERVICE - 14 API
        // ===================================================

        add(routes, "admin-get", admin, HttpMethod.GET, "ADMIN",
                "/admin/users",
                "/admin/users" + USER_ID,
                "/admin/roles",
                "/admin/packages",
                "/admin/packages/{membershipTier}",
                "/admin/dashboard",
                "/admin/audit-logs",
                "/admin/audit-logs/config-changes");

        add(routes, "admin-user-post", admin, HttpMethod.POST, "ADMIN",
                "/admin/users" + USER_ID + "/lock",
                "/admin/users" + USER_ID + "/unlock");

        add(routes, "admin-put", admin, HttpMethod.PUT, "ADMIN",
                "/admin/users" + USER_ID + "/role",
                "/admin/users" + USER_ID + "/membership",
                "/admin/packages/{membershipTier}");

        add(routes, "admin-user-delete", admin, HttpMethod.DELETE, "ADMIN",
                "/admin/users" + USER_ID);

        return routes.build();
    }

    /*
     * Đăng ký một nhóm route có chung:
     * - Microservice đích
     * - HTTP Method
     * - Chính sách quyền dự kiến
     *
     * Các path trong nhóm được nối OR; method và nhóm path được nối AND.
     * Không tạo route wildcard /**, không StripPrefix/RewritePath.
     */
    private static void add(
            RouteLocatorBuilder.Builder routes,
            String routeId,
            URI destination,
            HttpMethod method,
            String accessPolicy,
            String... paths
    ) {
        String[] fullPaths = new String[paths.length];

        for (int i = 0; i < paths.length; i++) {
            fullPaths[i] = API + paths[i];
        }

        routes.route(routeId, r -> r
                .method(method)
                .and()
                .path(fullPaths)
                .filters(f -> f
                        // Không tin cậy các header nội bộ do client gửi.
                        // Giữ Authorization để service tự xác thực JWT.
                        .removeRequestHeader("X-Internal-Api-Key")
                        .removeRequestHeader("X-Internal-Service-Token")
                        .removeRequestHeader("X-Admin-Access-Token"))
                // Metadata là nguồn chính sách cho GatewayAuthorizationFilter.
                .metadata("accessPolicy", accessPolicy)
                .uri(destination.toString()));
    }
}
