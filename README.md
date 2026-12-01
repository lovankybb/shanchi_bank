# Shanchi Mini-Bank

Hệ thống ngân hàng mini **Shanchi Bank** tích hợp **Keycloak (OAuth2 / OIDC / Client Credentials / BFF)**, **PostgreSQL**, **Redis**, **Spring Boot 3 (Java 21)** và **React + Vite (TypeScript)**.

---

## 1. Kiến trúc xác thực & phân quyền Keycloak

- **Realm**: `shanchi_realm` (định danh bằng số điện thoại `username`, tắt đăng nhập email `loginWithEmailAllowed=false`, yêu cầu attribute `pin_code_hash`).
- **Confidential Client**: `shanchi_be`
  - **Client Credentials (`grant_type=client_credentials`)**: Backend dùng tài khoản dịch vụ `service-account-shanchi_be` (có quyền `manage-users`, `manage-realm`) để gọi Keycloak Admin REST API tạo user mới, gán role `CUSTOMER`, tra cứu user và đặt lại mật khẩu.
  - **BFF Token Exchange (`grant_type=password`, `grant_type=refresh_token`, `/logout`)**: Custom Login UI gửi `phoneNumber` + `password` + `deviceId` tới Backend BFF; Backend trao đổi token với Keycloak, kiểm tra bảng `devices` (Device Binding) trong PostgreSQL và quản lý OTP challenge trên Redis.
  - **OAuth2 Resource Server**: Backend xác thực JWT Bearer token qua JWKS của `shanchi_realm` cho các endpoint bảo vệ (`/api/v1/auth/me`, `/api/v1/devices/**`).

---

## 2. Khởi chạy hạ tầng & Cấu hình Keycloak

```bash
# 1. Khởi động PostgreSQL, Keycloak (port 8180), Redis (port 6379)
docker compose up -d

# 2. Đảm bảo client shanchi_be bật Direct Access Grants & Service Accounts
./scripts/configure-keycloak.sh
```

Thông số mặc định lấy từ [.env](file:///home/lovanky/Projects/shanchi-bank/.env):
- **PostgreSQL**: `localhost:5432` — database `shanchi_bank_db` (Flyway tự động chạy migration [V1__init_schema.sql](file:///home/lovanky/Projects/shanchi-bank/backend/src/main/resources/db/migration/V1__init_schema.sql)).
- **Keycloak**: `http://localhost:8180` (`admin` / `admin`, realm `shanchi_realm`).
- **Redis**: `localhost:6379` (mật khẩu `redis`).

---

## 3. Chạy Backend (Spring Boot — Port `8081`)

```bash
cd backend
mvn test
mvn spring-boot:run
```

### Các API chính (`/api/v1`)
| Method | Endpoint | Mô tả |
| :--- | :--- | :--- |
| `POST` | `/api/v1/auth/register` | Kiểm tra hợp lệ & tạo OTP xác thực SĐT lưu Redis (in OTP ra log Backend `[OTP-SMS]`) |
| `POST` | `/api/v1/auth/register/verify` | Xác thực OTP đăng ký, tạo user Keycloak (qua `client_credentials`) + PostgreSQL (`users`, `accounts`, `devices`) kèm rollback bù trừ |
| `POST` | `/api/v1/auth/register/resend` | Tạo lại OTP đăng ký (giới hạn 5 lần/giờ) |
| `POST` | `/api/v1/auth/login` | Xác thực mật khẩu với Keycloak BFF: thiết bị cũ tin cậy đăng nhập thẳng không cần OTP; thiết bị mới (khi đã có thiết bị cũ) trả trạng thái xác nhận đổi thiết bị (`DEVICE_SWITCH_CONFIRMATION_REQUIRED`) |
| `POST` | `/api/v1/auth/login/device-switch/confirm` | Xác nhận đổi sang thiết bị mới và phát hành OTP SĐT Bước 1 (`DEVICE_SWITCH`, log OTP `[OTP-SMS]`, alias `/api/v1/auth/device/switch/confirm`) |
| `POST` | `/api/v1/auth/login/device-switch/cancel` | Hủy yêu cầu đổi thiết bị, giữ nguyên liên kết thiết bị cũ và đóng phiên tạm trên Keycloak (alias `/api/v1/auth/device/switch/cancel`) |
| `POST` | `/api/v1/auth/login/verify` | Xác thực OTP SĐT: nếu tài khoản chưa có thiết bị tin cậy thì gắn kết luôn; nếu đang đổi từ thiết bị cũ thì trả `DEVICE_TRANSFER_CODE_REQUIRED` chờ mã từ thiết bị cũ (alias `/api/v1/auth/device/verify`) |
| `POST` | `/api/v1/auth/login/device-switch/verify-transfer` | Bước 2: xác thực mã 6 số lấy từ thiết bị cũ, gắn kết thiết bị mới (`is_trusted = true`), hủy liên kết thiết bị cũ (`is_trusted = false`) và thu hồi session cũ trên Keycloak (alias `/api/v1/auth/device/switch/verify-transfer`) |
| `POST` | `/api/v1/auth/login/device-switch/cancel-transfer` | Hủy phiên chờ chuyển thiết bị ở Bước 2 và đóng phiên tạm trên Keycloak (alias `/api/v1/auth/device/switch/cancel-transfer`) |
| `POST` | `/api/v1/auth/login/resend` | Gửi lại OTP xác thực thiết bị (giới hạn 5 lần/giờ, alias `/api/v1/auth/device/resend`) |
| `POST` | `/api/v1/auth/refresh` | Làm mới `accessToken` & `refreshToken` qua Keycloak (yêu cầu `X-Device-Id` đang tin cậy) |
| `POST` | `/api/v1/auth/logout` | Thu hồi phiên trên Keycloak |
| `POST` | `/api/v1/auth/forgot-password` | Tạo OTP đặt lại mật khẩu lưu Redis |
| `POST` | `/api/v1/auth/reset-password` | Xác thực OTP & đặt lại mật khẩu trên Keycloak (qua `client_credentials`) |
| `GET` | `/api/v1/auth/me` | Lấy thông tin user, tài khoản thanh toán, danh sách thiết bị & thông báo chờ chuyển thiết bị (yêu cầu Bearer JWT) |
| `GET` | `/api/v1/devices` | Danh sách thiết bị của user (yêu cầu Bearer JWT) |
| `POST` | `/api/v1/devices/transfer-code` | Thiết bị cũ tin cậy xác thực Mã PIN Smart OTP để cấp mã chuyển giao 6 số cho thiết bị mới (yêu cầu Bearer JWT + `X-Device-Id`) |
| `DELETE` | `/api/v1/devices/{id}` | Thu hồi quyền tin cậy của thiết bị (yêu cầu Bearer JWT) |

---

## 4. Chạy Frontend (React + Vite — Port `3000`)

```bash
cd frontend
npm install
npm run dev
```

Mở trình duyệt tại `http://localhost:3000` (Vite tự proxy `/api` sang `http://127.0.0.1:8081`).

---

## 5. Tài liệu tham khảo
- File biến môi trường: [.env](file:///home/lovanky/Projects/shanchi-bank/.env)
- File Docker Compose: [docker-compose.yml](file:///home/lovanky/Projects/shanchi-bank/docker-compose.yml)
- Script khởi tạo Database: [docker/init-db.sql](file:///home/lovanky/Projects/shanchi-bank/docker/init-db.sql)
- Tài liệu nghiệp vụ eKYC: [docs/ekyc-specification.md](file:///home/lovanky/Projects/shanchi-bank/docs/ekyc-specification.md)
