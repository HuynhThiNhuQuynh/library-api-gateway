# LibHub — API Gateway

API Gateway là điểm truy cập tập trung của Web App và Mobile App trong hệ thống quản lý thư viện và đọc sách điện tử LibHub (PROJECT N4-K1).

## Kiến trúc và phạm vi

```mermaid
flowchart LR
    Web[Web App] --> Gateway[API Gateway :8080]
    Mobile[Mobile App] --> Gateway
    Gateway --> User[User & Wallet :5001]
    Gateway --> Book[Book & E-Reading :3002]
    Gateway --> Borrow[Borrow & Return :5003]
    Gateway --> Admin[Admin :4000]
```

Gateway định tuyến theo danh sách 74 tổ hợp method/path được chấp nhận, không truy cập database trực tiếp. Gateway xác thực JWT RS256, gọi introspection tại User Service để kiểm tra phiên và role hiện tại; mỗi service vẫn chịu trách nhiệm kiểm tra quyền nghiệp vụ và quyền sở hữu tài nguyên. Gateway không cấp JWT mới, không chuyển tiếp API nội bộ ra client.

| Công nghệ | Phiên bản cấu hình |
| --- | --- |
| Java release | 17 |
| Spring Boot | 4.0.11 |
| Spring Cloud | 2025.1.6 |
| Maven Wrapper | 3.10.2 |
| Gateway stack | Spring Cloud Gateway Server WebFlux |

Máy kiểm thử của nhóm sử dụng JDK 25. Chọn JDK tương thích với Spring Boot/Spring Cloud và Maven Wrapper của dự án. Không cần cài Node.js hoặc DB cho riêng Gateway.

## Cài đặt và cấu hình local

Mở terminal tại thư mục gốc repo (nơi chứa pom.xml, mvnw.cmd).
Sử dụng `.env.example` làm bảng tham chiếu tên biến. Spring Boot không tự đọc file .env trong dự án này. Phải nạp biến vào terminal trước khi khởi chạy Gateway.

Các service chạy local:

| Thành phần | URL |
| --- | --- |
| API Gateway | http://127.0.0.1:8080 |
| User & Wallet | http://127.0.0.1:5001 |
| Book & E-Reading | http://127.0.0.1:3002 |
| Borrow & Return | http://127.0.0.1:5003 |
| Admin | http://127.0.0.1:4000 |

User Service cấp public key RSA và key riêng theo chiều Gateway → User. Gateway không cần RSA private key. Lưu secret bên ngoài repo, không truyền qua chat nhóm công khai, không đưa vào .env.example.

Ví dụ PowerShell dành cho cây thư mục local E2E của Quỳnh:
```powershell
$keyFile = "..\..\.secrets\libhub-local-e2e-keys.env"
$lines = @(Get-Content -LiteralPath $keyFile |
    Where-Object { $_ -match '^GATEWAY_TO_USER_KEY=' })
if ($lines.Count -ne 1 -or $lines[0] -notmatch '^GATEWAY_TO_USER_KEY=[0-9a-fA-F]{64}$') {
    throw "Missing or invalid GATEWAY_TO_USER_KEY"
}
$env:GATEWAY_TO_USER_KEY = ($lines[0] -split '=', 2)[1]
$env:JWT_PUBLIC_KEY_LOCATION = "file:../../.secrets/user-access-public.pem"
$env:SPRING_PROFILES_ACTIVE = "local"
$env:GATEWAY_PORT = "8080"
$env:USER_SERVICE_URL = "http://127.0.0.1:5001"
$env:BOOK_SERVICE_URL = "http://127.0.0.1:3002"
$env:BORROW_SERVICE_URL = "http://127.0.0.1:5003"
$env:ADMIN_SERVICE_URL = "http://127.0.0.1:4000"
.\mvnw.cmd spring-boot:run
```

Nếu cấu trúc máy khác, sửa đường dẫn theo nơi quản lý public key và key được User cấp. Có thể dùng Start-Gateway-LocalSecurity.ps1 nếu chính sách PowerShell cho phép; nếu bị chặn, dùng các lệnh thủ công trên chứ không thay đổi chính sách bảo mật của máy.

Kiểm tra:
```powershell
Invoke-RestMethod -Uri "http://127.0.0.1:8080/actuator/health"
```
Mong đợi HTTP 200, status UP. Đây là health của Gateway, không đồng nghĩa mọi service đích đều sẵn sàng.

## Build và test

```powershell
.\mvnw.cmd clean package
```

Kết quả đã xác nhận ngày 22/12/2026 trên máy local: 37 tests, 0 failure, 0 error, BUILD SUCCESS.
JAR được tạo ở target/library-api-gateway-0.0.1-SNAPSHOT.jar. Sau khi nạp các biến cấu hình như trên, có thể chạy:

```powershell
java -jar .\target\library-api-gateway-0.0.1-SNAPSHOT.jar
```

Không commit thư mục target. Maven tests sử dụng fixture/stub và public key test, không cần bật 4 service thật.
Postman: import [collection Full Smoke](postman/LibHub_Gateway_Full_Smoke.postman_collection.json). Dùng environment local với gateway_url, reader_identifier, reader_password, admin_identifier, admin_password. Giữ các giá trị mật khẩu cục bộ; không export environment chứa thông tin thật. 14 request, 27 assertions; 27/27 đã đạt trên môi trường Local E2E. Chi tiết [kết quả test](docs/TEST_REPORT.md).

## Tích hợp FE/Mobile

- Base URL qua Gateway (local): http://127.0.0.1:8080.
- Xem [bảng định tuyến](docs/GATEWAY_ROUTES.md). Không thay các path, không tự gọi API nội bộ.
- Request đăng nhập/đăng ký và danh mục công khai không bắt buộc JWT. Các route được bảo vệ gửi header Authorization: Bearer access_token theo hợp đồng User Service.
- Lỗi 401: yêu cầu xác thực/phiên không hợp lệ; 403: không có quyền hoặc CORS bị từ chối; 404: không có route/API; 429: vượt rate limit (xem Retry-After); 503: service tạm không khả dụng; 504: downstream quá timeout.
- CORS local mặc định cho localhost/127.0.0.1 tại port 5173 và 3000; nếu dùng origin khác cần cấu hình GATEWAY_CORS_ALLOWED_ORIGINS. Không dùng wildcard.
- Mỗi Gateway request có X-Request-Id mới; dùng giá trị response header này khi báo lỗi. Không gửi token hoặc mật khẩu trong ảnh/log.
- Android native không dùng CORS như trình duyệt; trên máy/thiết bị khác phải dùng địa chỉ Gateway có thể truy cập được, không dùng loopback của thiết bị đó.

## LAN và triển khai

Profile lan bind 0.0.0.0 và yêu cầu URL thực của cả 4 service; cấu hình origin Web thực tế trước khi khởi động. Chỉ dùng LAN trong môi trường phát triển tin cậy với firewall phù hợp; không phơi trực tiếp dịch vụ nội bộ ra Internet.
HTTPS/TLS, reverse proxy, cấu hình production, phân vùng network và hạn mức chia sẻ đa instance chưa được triển khai hoặc kiểm chứng. Không dùng API key local E2E làm khóa production.

## Trạng thái bàn giao

- Cấu hình, routing, xác thực, introspection, RBAC, chặn internal API.
- CORS, timeout, rate limiting một instance, lỗi vận hành và request ID/logging.
- Maven build 37/37; Full Smoke 27/27 trên local.
- Cần kiểm thử lại sau khi các thành viên cập nhật User/Book và đồng bộ key thật do service nhận cấp. Kết quả hiện tại không đồng nghĩa đã bảo đảm production security hoặc kiểm thử toàn bộ 74 API riêng lẻ.

Xem thêm `HUONG_DAN_GW_SECURITY.md` và `HUONG_DAN_GW_OPERATIONS.md` nếu đã sao chép từ các gói triển khai trước.
