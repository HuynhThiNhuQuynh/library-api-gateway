# LibHub – Gói bảo mật API Gateway (GW-04 đến GW-07)

## 1. Phạm vi và kiến trúc

Gói overlay được tạo từ source Gateway Quỳnh gửi, giữ Spring Boot 4.0.11,
Spring Cloud 2025.1.6, Java release 17, 4 địa chỉ service và 74 tổ hợp
method/path nguyên trạng. Chỉ thêm Spring Security JOSE và thực thi metadata
`accessPolicy` đã có từ GW-03.

Luồng request bảo vệ:

1. WebFilter lọc header nội bộ / header danh tính do client giả mạo và path
   không canonical. Bao gồm `X-Internal-Api-Key`, `X-Internal-Service-Token`,
   `X-Admin-Access-Token`, `X-User-Id`, `X-User-Role` và các alias đã khai báo.
2. Route Locator tìm đúng HTTP method + path. Không tạo route wildcard; các API
   nội bộ, alias /api cũ, Swagger không được forward. Path không khớp vẫn 404.
3. GlobalFilter đọc policy của route đã match. Route PUBLIC (login, register,
   refresh, logout và danh mục sách) không bắt buộc access token. Route không có
   policy hợp lệ fail-closed.
4. Spring Security JOSE xác minh chữ ký RS256 bằng Public Key User Service.
   Kiểm tra typ=at+jwt, kid=user-access-v1, issuer, audience library-api,
   sub số nguyên dương, sid UUID canonical, iat/exp và nbf nếu có.
   TTL tối đa 3600s và dung sai thời gian 30s theo hợp đồng service.
5. POST trực tiếp tới User Service /api/v1/internal/oauth2/introspect với form
   token và token_type_hint=access_token; dùng GATEWAY_TO_USER_KEY riêng.
   Mỗi request bảo vệ kiểm tra lại, không cache. Đối chiếu sub/sid/iss/aud/
   iat/exp/token_type từ introspection với token đã verify. Role lấy từ response,
   không tin claim roles, không suy diễn thứ bậc Admin/Reader.
6. Nếu role được phép, chuyển JWT nguyên bản cùng method/path/query/body.
   Downstream vẫn kiểm tra phiên, quyền và ownership độc lập.

| Kết quả | HTTP | messageCode Gateway |
|---|---:|---|
| Thiếu Authorization | 401 | AUTHENTICATION_REQUIRED |
| Token sai/chữ ký sai/hết hạn | 401 | ACCESS_TOKEN_INVALID |
| Introspection active=false | 401 | SESSION_INACTIVE |
| Không đủ role | 403 | ACCESS_DENIED |
| Introspection sai schema, HTTP 401/403 nội bộ, timeout, lỗi mạng/5xx | 503 | SERVICE_UNAVAILABLE |
| Path mã hóa/mơ hồ | 400 | INVALID_REQUEST |
| Route không khớp | 404 | Mặc định Gateway |

Chỉ trả lỗi bảo mật từ Gateway, không ghi token, khóa hoặc body nội bộ vào log.
Message lỗi theo envelope success/messageCode/message/data. 401 có
WWW-Authenticate Bearer, các lỗi này có Cache-Control: no-store.
Path chỉ chứa ASCII canonical theo các endpoint đã chốt: từ chối %, ;,
backslash, double slash, dot segments trong path; query vẫn có thể URL encode.

## 2. Áp dụng một lần

- Dừng riêng API Gateway bằng Ctrl+C. Giữ User, Book, Borrow, Admin đang chạy.
- Sao lưu source hiện tại hoặc tạo commit/nhánh Git nếu đã kiểm tra không chứa
  secret. Không commit .env/.secrets.
- Giải nén ZIP **vào gốc library-api-gateway** (nơi có pom.xml, mvnw.cmd),
  ghi đè những file trùng trong src và pom.xml. Giữ nguyên mvnw, .mvn, .git,
  .env, .env.example. ZIP không có target, key thật hay file build.
- Gói chỉ có source, script và Postman collection. Không sửa source 4 service.

Chạy một lệnh kiểm tra toàn bộ ở PowerShell:

```powershell
.\mvnw.cmd clean test
```

Test context dùng RSA và key sinh trong JVM test. Không cần nạp key thật, DB
hay khởi động các service thật. Các test mới có mock HTTP listener trên port
ngẫu nhiên, kiểm tra cả chữ ký, role, session inactive, timeout, lỗi upstream,
chặn path/header, query, body và chính sách route. Nếu test lỗi, gửi phần
[ERROR] (không gửi JWT/key). Không dùng skipTests để báo nghiệm thu.

## 3. Chạy Gateway với bộ khóa Local E2E

Từ gốc library-api-gateway:

```powershell
.\Start-Gateway-LocalSecurity.ps1
```

Script đọc GATEWAY_TO_USER_KEY từ ../../.secrets/libhub-local-e2e-keys.env,
dùng ../../.secrets/user-access-public.pem, nạp process env và chạy profile
local ở 127.0.0.1:8080. Không in hoặc lưu key vào source.

Nếu PowerShell chặn chạy script, dùng các lệnh thủ công tại cùng terminal
(không cần thay đổi ExecutionPolicy):

```powershell
$keyFile = "..\..\.secrets\libhub-local-e2e-keys.env"
$lines = @(Get-Content -LiteralPath $keyFile |
    Where-Object { $_ -match '^GATEWAY_TO_USER_KEY=' })
if ($lines.Count -ne 1 -or $lines[0] -notmatch '^GATEWAY_TO_USER_KEY=[0-9a-fA-F]{64}$') {
    throw "Gateway key missing or invalid"
}
$env:GATEWAY_TO_USER_KEY = ($lines[0] -split "=", 2)[1]
$env:JWT_PUBLIC_KEY_LOCATION = "file:../../.secrets/user-access-public.pem"
$env:SPRING_PROFILES_ACTIVE = "local"
$env:USER_SERVICE_URL = "http://127.0.0.1:5001"
$env:BOOK_SERVICE_URL = "http://127.0.0.1:3002"
$env:BORROW_SERVICE_URL = "http://127.0.0.1:5003"
$env:ADMIN_SERVICE_URL = "http://127.0.0.1:4000"
$env:GATEWAY_PORT = "8080"
.\mvnw.cmd spring-boot:run
```

Thiếu key hoặc public key không hợp lệ: Gateway cố ý không khởi động.
Không dùng Private Key trên Gateway. Khi nhóm cấp key chính thức, đổi giá trị
GATEWAY_TO_USER_KEY ở file bảo mật cục bộ cho khớp với User, không sửa code.

## 4. Một đợt Postman duy nhất

Import file `LibHub_Gateway_Security_Smoke.postman_collection.json`.
Chọn Environment **LibHub - Local E2E**, có gateway_url, reader_identifier,
reader_password, admin_identifier, admin_password. Không nhập giá trị mật khẩu
vào collection hoặc chia sẻ giá trị lên workspace.

Chọn Run collection, chạy theo đúng thứ tự. Login Reader/Admin tự lấy token
dùng trong run, không ghi đè reader_token/admin_token trong Environment.
Kỳ vọng Health, public books, login/profile/history/packages 200;
missing token 401; Reader vào Admin 403; internal route 404. Reader/Admin
phải là tài khoản test tồn tại và còn ACTIVE; các service phải đang chạy.

## 5. Trạng thái kiểm chứng và giới hạn

- Đối chiếu mã nguồn 74 route và hợp đồng thực tế của User đã cung cấp.
- Kiểm tra cú pháp toàn bộ 17 file Java ở source level 17: không có lỗi cú pháp.
- Biên dịch tĩnh các lớp Gateway không phụ thuộc JOSE bằng thư viện thực tế
  trong artifact Gateway người dùng gửi: thành công. Lớp kiểm tra JWT JOSE
  không thể biên dịch/kiểm thử tại đây vì thiếu dependency mới.
- Môi trường soạn gói không tải được Maven Wrapper từ Maven Central. Do đó
  chưa xác nhận kết quả Maven build/test. Chạy clean test trên máy Quỳnh để
  nghiệm thu trước khi merge hoặc sử dụng ngoài môi trường phát triển.
- User Service phiên bản hiện tại còn chưa thực thi xác thực API Key đầy đủ.
  Gateway gửi key đúng hợp đồng và không bỏ qua introspection; chỉ có thể
  xác nhận xác thực liên service thật khi User cập nhật và dùng key khớp.
- Chưa triển khai CORS, timeout cho tất cả upstream, rate limiting, chuẩn hóa
  lỗi kết nối downstream, TLS, logging/metrics nâng cao, chặn truy cập trực
  tiếp các port từ mạng không tin cậy. Các nội dung vận hành này ở đợt sau.
- Không bổ sung VNPAY callback, route nội bộ hay API ngoài hợp đồng 74 route.
