# Danh sách API định tuyến LibHub

Nguồn: GatewayRouteConfig.java của bản Security + Operations đã build thành công.

Base URL local: `http://127.0.0.1:8080`. Gateway bảo toàn method/path/query/body; không tự thay đổi hợp đồng request/response của service.

ID số được match bằng regex [0-9]+ tại các vị trí được khai báo. Tham số như sessionId/topUpId/purchaseId/membershipTier do service kiểm tra.

| Service | Method | Path | Access policy |
| --- | --- | --- | --- |
| user | POST | `/api/v1/auth/login` | `PUBLIC` |
| user | POST | `/api/v1/auth/register` | `PUBLIC` |
| user | POST | `/api/v1/auth/register/request-code` | `PUBLIC` |
| user | POST | `/api/v1/auth/refresh` | `PUBLIC` |
| user | POST | `/api/v1/auth/logout` | `PUBLIC` |
| user | POST | `/api/v1/auth/google` | `PUBLIC` |
| user | POST | `/api/v1/auth/google/register` | `PUBLIC` |
| user | POST | `/api/v1/auth/forgot-password/request-code` | `PUBLIC` |
| user | POST | `/api/v1/auth/reset-password` | `PUBLIC` |
| user | GET | `/api/v1/users/me` | `AUTHENTICATED` |
| user | GET | `/api/v1/users/me/sessions` | `AUTHENTICATED` |
| user | GET | `/api/v1/users/me/wallet/transactions` | `AUTHENTICATED` |
| user | GET | `/api/v1/users/me/wallet/top-ups/{topUpId}` | `AUTHENTICATED` |
| user | GET | `/api/v1/users/me/membership/purchases/{purchaseId}` | `AUTHENTICATED` |
| user | PATCH | `/api/v1/users/me` | `AUTHENTICATED` |
| user | PUT | `/api/v1/users/me/password` | `AUTHENTICATED` |
| user | POST | `/api/v1/users/me/password/request-code` | `AUTHENTICATED` |
| user | POST | `/api/v1/users/me/password/set` | `AUTHENTICATED` |
| user | POST | `/api/v1/users/me/sessions/revoke-others` | `AUTHENTICATED` |
| user | POST | `/api/v1/users/me/wallet/top-ups` | `AUTHENTICATED` |
| user | DELETE | `/api/v1/users/me/sessions/{sessionId}` | `AUTHENTICATED` |
| user | POST | `/api/v1/users/me/membership/purchases` | `READER` |
| book | GET | `/api/v1/books` | `PUBLIC` |
| book | GET | `/api/v1/books/{id}` | `PUBLIC` |
| book | GET | `/api/v1/books/{id}/reviews` | `PUBLIC` |
| book | GET | `/api/v1/categories` | `PUBLIC` |
| book | GET | `/api/v1/authors` | `PUBLIC` |
| book | GET | `/api/v1/publishers` | `PUBLIC` |
| book | GET | `/api/v1/books/{id}/ebook/read` | `READER` |
| book | GET | `/api/v1/books/{id}/ebook/progress` | `READER` |
| book | GET | `/api/v1/me/reading-history` | `READER` |
| book | POST | `/api/v1/books/{id}/reviews` | `READER` |
| book | PUT | `/api/v1/books/{id}/ebook/progress` | `READER` |
| book | GET | `/api/v1/books/{id}/inventory-logs` | `LIBRARIAN_OR_ADMIN` |
| book | GET | `/api/v1/books/{id}/reviews/moderation` | `LIBRARIAN_OR_ADMIN` |
| book | POST | `/api/v1/books` | `LIBRARIAN_OR_ADMIN` |
| book | POST | `/api/v1/books/{id}/restock` | `LIBRARIAN_OR_ADMIN` |
| book | POST | `/api/v1/categories` | `LIBRARIAN_OR_ADMIN` |
| book | POST | `/api/v1/authors` | `LIBRARIAN_OR_ADMIN` |
| book | POST | `/api/v1/publishers` | `LIBRARIAN_OR_ADMIN` |
| book | PUT | `/api/v1/books/{id}` | `LIBRARIAN_OR_ADMIN` |
| book | PUT | `/api/v1/books/{id}/ebook` | `LIBRARIAN_OR_ADMIN` |
| book | PUT | `/api/v1/categories/{id}` | `LIBRARIAN_OR_ADMIN` |
| book | PUT | `/api/v1/authors/{id}` | `LIBRARIAN_OR_ADMIN` |
| book | PUT | `/api/v1/publishers/{id}` | `LIBRARIAN_OR_ADMIN` |
| book | DELETE | `/api/v1/books/{id}` | `LIBRARIAN_OR_ADMIN` |
| book | DELETE | `/api/v1/books/{id}/ebook` | `LIBRARIAN_OR_ADMIN` |
| book | DELETE | `/api/v1/categories/{id}` | `LIBRARIAN_OR_ADMIN` |
| book | DELETE | `/api/v1/authors/{id}` | `LIBRARIAN_OR_ADMIN` |
| book | DELETE | `/api/v1/publishers/{id}` | `LIBRARIAN_OR_ADMIN` |
| book | PATCH | `/api/v1/books/{id}/review/{reviewId}/hide` | `LIBRARIAN_OR_ADMIN` |
| borrow | POST | `/api/v1/borrows` | `READER` |
| borrow | GET | `/api/v1/borrows` | `LIBRARIAN_OR_ADMIN` |
| borrow | GET | `/api/v1/borrows/overdue` | `LIBRARIAN_OR_ADMIN` |
| borrow | GET | `/api/v1/borrows/me` | `READER` |
| borrow | GET | `/api/v1/borrows/{id}` | `READER_OR_LIBRARIAN` |
| borrow | PUT | `/api/v1/borrows/{id}/approve` | `LIBRARIAN` |
| borrow | PUT | `/api/v1/borrows/{id}/reject` | `LIBRARIAN` |
| borrow | PUT | `/api/v1/borrows/{id}/return` | `LIBRARIAN` |
| borrow | GET | `/api/v1/users/{userId}/borrows` | `READER_OR_LIBRARIAN_OR_ADMIN` |
| admin | GET | `/api/v1/admin/users` | `ADMIN` |
| admin | GET | `/api/v1/admin/users/{userId}` | `ADMIN` |
| admin | GET | `/api/v1/admin/roles` | `ADMIN` |
| admin | GET | `/api/v1/admin/packages` | `ADMIN` |
| admin | GET | `/api/v1/admin/packages/{membershipTier}` | `ADMIN` |
| admin | GET | `/api/v1/admin/dashboard` | `ADMIN` |
| admin | GET | `/api/v1/admin/audit-logs` | `ADMIN` |
| admin | GET | `/api/v1/admin/audit-logs/config-changes` | `ADMIN` |
| admin | POST | `/api/v1/admin/users/{userId}/lock` | `ADMIN` |
| admin | POST | `/api/v1/admin/users/{userId}/unlock` | `ADMIN` |
| admin | PUT | `/api/v1/admin/users/{userId}/role` | `ADMIN` |
| admin | PUT | `/api/v1/admin/users/{userId}/membership` | `ADMIN` |
| admin | PUT | `/api/v1/admin/packages/{membershipTier}` | `ADMIN` |
| admin | DELETE | `/api/v1/admin/users/{userId}` | `ADMIN` |

Tổng: 74 API (User 22, Book 29, Borrow 9, Admin 14).

Health Gateway: GET /actuator/health (không thuộc 74 API nghiệp vụ). API nội bộ không được expose qua Gateway. Với các API mà role là AUTHENTICATED, role nghiệp vụ và ownership vẫn do service kiểm tra.
