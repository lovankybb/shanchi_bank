# Tài liệu Nghiệp vụ & Kiến trúc eKYC (Mini Bank)

Tài liệu này quy định chi tiết nghiệp vụ mở tài khoản trực tuyến (eKYC), luồng tương tác người dùng, các chốt chặn phòng chống gian lận và thiết kế kiến trúc kỹ thuật tương ứng.

---

## 1. Ba chốt chặn công nghệ cốt lõi

Để đảm bảo người dùng có thể tự mở tài khoản tại nhà mà không bị mạo danh, hệ thống áp dụng 3 lớp bảo vệ công nghệ:

1. **OCR (Optical Character Recognition - Nhận dạng quang học):**
   - Chụp ảnh 2 mặt giấy tờ tùy thân (CCCD gắn chip / Hộ chiếu).
   - Tự động bóc tách thông tin text: Số định danh cá nhân, Họ tên, Ngày sinh, Quê quán, Địa chỉ thường trú.
   - Trích xuất ảnh chân dung gốc trên thẻ.
2. **Liveness Detection & Face Matching (Kiểm tra thực thể sống & Khớp khuôn mặt):**
   - Yêu cầu người dùng quay video ngắn hoặc cử động trực tiếp trước camera (quay trái, phải, mỉm cười, chớp mắt hoặc đọc to dãy số ngẫu nhiên hiển thị trên màn hình).
   - Ngăn chặn triệt để hành vi giả mạo: sử dụng ảnh tĩnh, in ấn 3D, mặt nạ silicon, hoặc phát video quay lại từ màn hình khác (replay attack).
   - So sánh sinh trắc học khuôn mặt từ video thời gian thực với ảnh chân dung trích xuất từ chip/giấy tờ.
3. **Quét chip NFC (Giao tiếp tầm gần - Tiêu chuẩn Quyết định 2345/QĐ-NHNN):**
   - Yêu cầu người dùng áp thẻ CCCD gắn chip vào mặt lưng điện thoại để đọc dữ liệu mã hóa nguyên bản từ Bộ Công An.
   - Loại bỏ 100% rủi ro sử dụng thẻ phôi giả hoặc chỉnh sửa ảnh thẻ vật lý.

---

## 2. Quy tắc nghiệp vụ (Business Rules)

* **Phân tầng tài khoản & Kiểm soát hạn mức (Transaction Limit):**
  * **Level 1 (eKYC hoàn tất qua App):** Hạn mức giao dịch tối đa quy định (ví dụ: 100 triệu VND/tháng).
  * **Level 2 (Full KYC tại quầy giao dịch):** Nâng hạn mức lên hàng tỷ VND hoặc không giới hạn sau khi nhân viên ngân hàng kiểm tra trực tiếp.
* **Tỷ lệ khớp khuôn mặt:** Ngưỡng chấp nhận (threshold) tối thiểu (ví dụ: $\ge 85\%$). Dưới ngưỡng này sẽ yêu cầu thực hiện lại hoặc từ chối phiên eKYC.
* **Giới hạn số lần thử OTP:** Tối đa 5 lần gửi/xác thực lại trong vòng 1 giờ cho mỗi số điện thoại.

---

## 3. Luồng nghiệp vụ eKYC (Workflow 5 bước)

```mermaid
sequenceDiagram
    autonumber
    actor User as Người dùng (App)
    participant Redis as Redis (Session Tạm)
    participant ThirdParty as Dịch vụ eKYC / NFC
    participant DB as PostgreSQL (Core DB)

    Note over User, Redis: Bước 1: Khởi tạo SĐT & OTP
    User->>Redis: Nhập SĐT -> Gửi OTP -> Xác thực OTP
    Redis-->>User: Khởi tạo ekyc_session:{phone_number} (TTL 30m)

    Note over User, ThirdParty: Bước 2: Chụp CCCD & Quét chip NFC
    User->>ThirdParty: Chụp 2 mặt CCCD (OCR) & Áp thẻ đọc chip NFC
    ThirdParty-->>Redis: Lưu OCR Data & Hash dữ liệu chip vào Session

    Note over User, ThirdParty: Bước 3: Face Matching & Liveness
    User->>ThirdParty: Quay video cử động / Đọc số
    ThirdParty-->>Redis: Đánh giá độ sống & Lưu face_liveness_score

    Note over User, Redis: Bước 4: Chọn số tài khoản
    User->>Redis: Chọn số TK (Trùng SĐT / Số phong thủy / Nickname)

    Note over User, DB: Bước 5: Thiết lập bảo mật & Device Binding
    User->>DB: Đặt Mật khẩu + PIN Smart OTP + Đăng ký Device (UUID/MAC)
    Note over DB: Thực hiện Transaction ACID chuyển toàn bộ data từ Redis sang DB
    DB-->>User: Mở tài khoản thành công!
```

### Chi tiết các bước:
1. **Bước 1: Khởi tạo bằng Số điện thoại & OTP:** Định danh sơ bộ, xác minh quyền sở hữu số điện thoại.
2. **Bước 2: Thu thập giấy tờ & Quét NFC:** Chụp 2 mặt CCCD, áp thẻ vào lưng điện thoại để trích xuất dữ liệu gốc chống giả mạo.
3. **Bước 3: Face Matching & Liveness:** Quay video kiểm tra thực thể sống và so khớp với ảnh gốc từ chip CCCD.
4. **Bước 4: Chọn số tài khoản:** Người dùng chủ động chọn số tài khoản (trùng SĐT, số đẹp, nickname).
5. **Bước 5: Thiết lập bảo mật & Device Binding:**
   - Đặt mật khẩu đăng nhập tài khoản.
   - Thiết lập mã PIN cho Smart OTP.
   - **Device Binding:** Lưu trữ mã định danh máy (`device_id`: UUID/MAC), gán làm thiết bị tin cậy duy nhất (`is_trusted = true`). Khi đăng nhập trên thiết bị lạ, hệ thống sẽ yêu cầu tái xác thực eKYC/OTP.

---

## 4. Thiết kế Kiến trúc Kỹ thuật

### 4.1. Giai đoạn tạm (In-Progress eKYC) — Lưu trên Redis
Trong quá trình thực hiện 5 bước, người dùng có thể thoát ứng dụng bất cứ lúc nào. Sử dụng Redis để quản lý session tạm thời, tránh tạo dữ liệu rác trong RDBMS:

* **Redis Key:** `ekyc_session:{phone_number}`
* **TTL (Time-To-Live):** `1800` giây (30 phút). Hết hạn session sẽ tự động hủy, người dùng phải thực hiện lại từ đầu.
* **Cấu trúc dữ liệu (JSON Value):**
```json
{
  "step_completed": 3,
  "ocr_data": {
    "id_number": "00120000xxxx",
    "full_name": "NGUYEN VAN A",
    "dob": "1995-05-20",
    "gender": "MALE",
    "address": "Phường Bến Nghé, Quận 1, TP. Hồ Chí Minh"
  },
  "nfc_data_hash": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
  "face_liveness_score": 96.5,
  "otp_verify_attempts": 1,
  "created_at": 1732451400
}
```

---

### 4.2. Giai đoạn hoàn tất (Committed) — PostgreSQL
Khi người dùng hoàn tất bước cuối, hệ thống thực thi một Transaction toàn vẹn (ACID) để đổ dữ liệu từ Redis vào PostgreSQL và dọn dẹp session Redis.

```sql
-- Kích hoạt extension hỗ trợ UUID nếu chưa có
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- 1. Bảng users: Thông tin tài khoản đăng nhập
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    phone_number VARCHAR(20) UNIQUE NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    pin_code_hash VARCHAR(255) NOT NULL, -- Dùng cho Smart OTP
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE', -- PENDING, ACTIVE, BLOCKED
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

-- 2. Bảng ekyc_profiles: Thông tin định danh cá nhân (Quan hệ 1-1 với users)
CREATE TABLE ekyc_profiles (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id UUID UNIQUE NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    id_card_number VARCHAR(20) UNIQUE NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    dob DATE NOT NULL,
    gender VARCHAR(10) NOT NULL,
    address TEXT NOT NULL,
    is_nfc_verified BOOLEAN NOT NULL DEFAULT FALSE, -- Xác nhận quét chip (chuẩn QĐ 2345)
    kyc_level INT NOT NULL DEFAULT 1,               -- 1: eKYC (hạn mức cơ bản), 2: KYC tại quầy
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

-- 3. Bảng accounts: Tài khoản thanh toán (Quan hệ 1-N với users)
CREATE TABLE accounts (
    account_number VARCHAR(30) PRIMARY KEY,        -- Hỗ trợ số trùng SĐT hoặc số đẹp
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    account_type VARCHAR(20) NOT NULL DEFAULT 'PAYMENT', -- PAYMENT, SAVING
    balance NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    currency VARCHAR(3) NOT NULL DEFAULT 'VND',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',  -- ACTIVE, LOCKED, CLOSED
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_account_positive_balance CHECK (balance >= 0)
);

-- 4. Bảng devices: Thiết bị tin cậy (Device Binding)
CREATE TABLE devices (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    device_id VARCHAR(100) NOT NULL,              -- UUID thiết bị / Android ID / IDFV
    is_trusted BOOLEAN NOT NULL DEFAULT TRUE,
    public_key TEXT,                              -- Khóa công khai verify chữ ký Smart OTP
    last_signedin_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_user_device UNIQUE (user_id, device_id)
);

-- Tạo chỉ mục tối ưu truy vấn
CREATE INDEX idx_users_phone ON users(phone_number);
CREATE INDEX idx_ekyc_id_card ON ekyc_profiles(id_card_number);
CREATE INDEX idx_accounts_user ON accounts(user_id);
CREATE INDEX idx_devices_user_trusted ON devices(user_id, is_trusted);
```
