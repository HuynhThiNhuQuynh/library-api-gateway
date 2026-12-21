# Kết quả kiểm thử API Gateway – Local E2E

Ngày xác nhận: 22/12/2026. Nguồn: log Maven và ảnh Postman Runner do Quỳnh gửi trong quá trình triển khai.

| Đợt | Kết quả |
| --- | --- |
| Security package (Maven) | 29/29 test đạt |
| Security Smoke (Postman) | 18/18 assertions, 10 requests |
| Security + Operations (Maven) | 37/37 test đạt |
| Full Smoke (Postman) | 27/27 assertions, 14 requests |
| Build JAR | BUILD SUCCESS; 37 test, 0 failure, 0 error, 0 skipped |

Full Smoke chạy 1 iteration; tổng thời gian 4,329 giây; phản hồi trung bình 101 ms (một lần chạy local, không phải benchmark tải).

## Phạm vi

- Health, public books, missing token, đăng nhập Reader/Admin, reader profile, lịch sử mượn, Reader bị chặn Admin route, Admin lấy packages, internal route bị chặn.
- Origin cho phép / không cho phép, preflight, request ID, envelope cho route không tồn tại.
- Maven includes kiểm thử JWT, introspection, role, route, rate-limit, timeout, lỗi kết nối bằng stub.

## Giới hạn

Smoke test không bao phủ từng tổ hợp method/path của toàn bộ 74 API hoặc mọi nhánh nghiệp vụ. Các key E2E là cấu hình local; sau khi cập nhật service và đồng bộ key cần chạy lại. Tích hợp TLS/production, kiểm thử tải, kiểm thử phân tán và xác nhận trên mạng LAN ngoài phạm vi kết quả này.
