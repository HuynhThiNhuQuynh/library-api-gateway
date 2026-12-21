# LibHub API Gateway — Bản tích hợp bảo mật và vận hành

## 1. Phạm vi
Giữ nguyên 74 API, metadata quyền, JWT RS256, introspection, RBAC và chặn header nội bộ của bản GW-04–GW-07 (29 Maven tests và 18 assertions Postman đã đạt trên máy Quỳnh trước khi cập nhật).
Bổ sung CORS, timeout, rate limit, lỗi Gateway và request ID/logging. Không đổi phiên bản Maven/Spring, không sửa 4 service khác, không có private key/password/API key thật trong ZIP.

## 2. Cài đặt (Windows)
1. Dừng riêng Gateway bằng Ctrl+C. Giữ User, Book, Borrow, Admin chạy.
2. Nếu đang dùng repo Git, kiểm tra git status; lưu/backup các thay đổi riêng trước khi ghi đè. Không dùng git reset/clean.
3. Giải nén ZIP vào thư mục riêng trong Downloads. Từ thư mục giải nén, sao chép và hợp nhất `src`, ghi đè `pom.xml`, sao chép `Start-Gateway-LocalSecurity.ps1` vào thư mục gốc `library-api-gateway` (cạnh mvnw.cmd).
4. Không sao chép .env, .secrets, target hoặc .git; giữ nguyên dữ liệu local và key.
5. Mở PowerShell tại library-api-gateway. Chạy:
   ```powershell
   .\mvnw.cmd clean test
   ```
   Dự kiến 37 tests (29 cũ + 8 mới), không failure/error. Test mới dùng RSA test và HTTP stub, không cần khởi động service thật.
6. Nếu test thành công, chạy:
   ```powershell
   .\Start-Gateway-LocalSecurity.ps1
   ```
   Nếu PowerShell chặn execution policy, sử dụng lệnh thủ công trong HUONG_DAN_GW_SECURITY.md thay vì tắt chính sách của cả máy. Script đọc khóa local cũ từ thư mục Project N4-K1/.secrets, không in giá trị.
7. Trong Postman, import trực tiếp JSON LibHub_Gateway_Full_Smoke.postman_collection.json từ thư mục giải nén. Chọn LibHub - Local E2E; giữ các biến đăng nhập đã dùng ở bản security. Runner: Functional, Local, 14/14 requests theo thứ tự, 1 iteration, không delay, không giữ biến/cookies. Dự kiến 27 assertions đạt. Không cần tạo request thủ công hoặc chạy lại riêng collection cũ.
8. Chạy `.\mvnw.cmd clean package` sau khi xác nhận smoke thành công (test tiếp tục được chạy). Không đưa các key, .env hoặc target lên GitHub.

## 3. Cấu hình vận hành
| Biến | Mặc định | Ý nghĩa |
| --- | --- | --- |
| GATEWAY_CORS_ALLOWED_ORIGINS | Local: localhost/127.0.0.1 port 5173 và 3000; LAN: rỗng | Danh sách origin chính xác, ngăn cách bằng dấu phẩy, không có wildcard hoặc dấu / ở cuối. |
| GATEWAY_CONNECT_TIMEOUT_MS | 2000 | Thời gian chờ kết nối HTTP downstream (ms). |
| GATEWAY_RESPONSE_TIMEOUT | 15s | Thời gian đợi header phản hồi downstream theo Spring Cloud Gateway; không phải thời hạn tổng cho streaming body. |
| GATEWAY_INTROSPECTION_TIMEOUT | 3s | Giới hạn riêng của User introspection; giữ từ bản security. |
| GATEWAY_REQUESTS_PER_MINUTE | 240 | Số request API được phép mỗi cửa sổ cố định 60s trên mỗi peer. |
| GATEWAY_AUTH_REQUESTS_PER_MINUTE | 30 | Hạn mức bổ sung của nhóm user-auth-post (login/register/OTP/refresh/logout). |
| GATEWAY_MAX_TRACKED_CLIENTS | 4096 | Giới hạn bộ nhớ theo số peer/cửa sổ; đầy thì từ chối peer mới tới cửa sổ kế tiếp. |

- Web FE sử dụng JWT trong Authorization Bearer; CORS không cho cookie cross-origin. Nếu FE dùng origin khác, cập nhật GATEWAY_CORS_ALLOWED_ORIGINS và khởi động lại Gateway. Native Android HTTP client không chịu CORS như trình duyệt.
- OPTIONS preflight được Gateway trả trực tiếp, không gọi backend, kể cả cho path chưa có route. Request thực tế vẫn phải match method/path được phép và qua RBAC; preflight không mở API nội bộ.
- Rate limit áp dụng với API có route, trước xác thực. Không áp dụng cho actuator/health, preflight hoặc path không khớp.
- Rate limit local theo IP peer trực tiếp (không tin X-Forwarded-For); dùng bộ nhớ một instance, reset theo cửa sổ 60s, không phải hạn mức theo tài khoản. NAT/proxy có thể chia sẻ hạn mức; có thể burst ở ranh giới cửa sổ. Triển khai nhiều instance cần rate limit dùng chung và cấu hình trusted proxy.
- X-Request-Id mới được tạo mỗi request, ghi đè giá trị client, chuyển đến service và trả lại client. Log method, route id, status và thời gian đến response commit; không log body, query, token hay key. Không bật HTTP wiretap.
- Error envelope Gateway: 404 ROUTE_NOT_FOUND, 429 RATE_LIMIT_EXCEEDED (Retry-After), 503 SERVICE_UNAVAILABLE khi downstream mất kết nối, 504 GATEWAY_TIMEOUT khi quá timeout. Introspection lỗi vẫn 503. CORS bị từ chối 403 theo Spring, có thể không có JSON body. Phản hồi HTTP nghiệp vụ của backend được giữ nguyên body/status; nếu response đã commit, không thể đổi thành JSON lỗi.
- Không tự động retry request để tránh tạo bản ghi/giao dịch trùng.

## 4. Tích hợp cho nhóm
Local: 127.0.0.1:8080. Profile LAN vẫn cần địa chỉ service thực tế, danh sách origin FE chính xác và firewall thích hợp. Không đưa localhost vào base URL trên thiết bị khác.
TLS chưa bật/chưa kiểm chứng: HTTP local/LAN chỉ dành cho phát triển, không truyền credentials thực qua mạng không tin cậy. Triển khai thật cần HTTPS, server-side TLS/reverse proxy cấu hình phù hợp, cách ly backend và kiểm tra key sau khi member cập nhật. Các bí mật local E2E không dùng làm khóa production.

## 5. Mức kiểm chứng
Source production mới được kiểm tra cú pháp và compile các lớp vận hành trên thư viện Spring Cloud Gateway 5.0.6 thực tế. Thử HTTP với service stub: CORS hợp lệ, preflight, origin bị từ chối, 401 kèm CORS, request ID, timeout 504, bảo toàn downstream 418, 404 nội bộ, auth rate limit 429, và kết nối lỗi 503 đã đạt. Môi trường kiểm tra không có JOSE/Maven dependency đầy đủ nên thử HTTP vận hành dùng verifier stub chỉ trong workspace, không chứa trong ZIP; KHÔNG phải kiểm chứng lại JWT. Cần chạy Maven 37 tests và Postman 27 assertions trên máy Quỳnh để hoàn tất phiên bản mới.

Tham khảo property prefix Spring Cloud Gateway 5.0.6: https://docs.spring.io/spring-cloud-gateway/reference/5.0/configprops.html
