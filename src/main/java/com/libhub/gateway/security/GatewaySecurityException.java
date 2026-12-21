/*
 * Vai trò: lỗi bảo mật có kiểu rõ ràng, không mang JWT, API Key,
 * nội dung lỗi upstream hay dữ liệu cá nhân ra response/log.
 */
package com.libhub.gateway.security;

final class GatewaySecurityException extends RuntimeException {
    enum Reason {
        AUTHENTICATION_REQUIRED(401, "AUTHENTICATION_REQUIRED", "Cần xác thực người dùng"),
        ACCESS_TOKEN_INVALID(401, "ACCESS_TOKEN_INVALID", "Access token không hợp lệ hoặc đã hết hạn"),
        SESSION_INACTIVE(401, "SESSION_INACTIVE", "Phiên xác thực không còn hiệu lực"),
        ACCESS_DENIED(403, "ACCESS_DENIED", "Bạn không có quyền thực hiện thao tác này"),
        INVALID_PATH(400, "INVALID_REQUEST", "Đường dẫn request không hợp lệ"),
        SERVICE_UNAVAILABLE(503, "SERVICE_UNAVAILABLE", "Dịch vụ xác thực tạm thời không khả dụng");

        final int status;
        final String code;
        final String message;

        Reason(int status, String code, String message) {
            this.status = status;
            this.code = code;
            this.message = message;
        }
    }

    private final Reason reason;

    GatewaySecurityException(Reason reason) {
        super(reason.code, null, false, false);
        this.reason = reason;
    }

    Reason reason() {
        return reason;
    }
}
