package com.shanchibank.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // Validation & Generic
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Dữ liệu đầu vào không hợp lệ"),
    INVALID_JSON(HttpStatus.BAD_REQUEST, "Dữ liệu yêu cầu không hợp lệ"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Hệ thống đang gặp sự cố, vui lòng thử lại sau"),

    // Account, User & Device
    PHONE_ALREADY_REGISTERED(HttpStatus.CONFLICT, "Số điện thoại này đã được đăng ký"),
    ACCOUNT_NUMBER_TAKEN(HttpStatus.CONFLICT, "Số tài khoản đã tồn tại, vui lòng chọn số khác"),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ người dùng"),
    DEVICE_NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy thiết bị"),
    ACCOUNT_BLOCKED(HttpStatus.FORBIDDEN, "Tài khoản của bạn đã bị khóa"),
    ACCOUNT_DISABLED(HttpStatus.FORBIDDEN, "Tài khoản của bạn hiện đang bị khóa"),

    // Auth & Rate Limiting
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Số điện thoại hoặc mật khẩu không chính xác"),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại"),
    DEVICE_NOT_TRUSTED(HttpStatus.UNAUTHORIZED, "Thiết bị hiện tại chưa được liên kết hoặc đã bị hủy liên kết. Vui lòng đăng nhập lại."),
    LOGIN_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "Bạn đã nhập sai mật khẩu quá nhiều lần. Vui lòng thử lại sau ít phút."),

    // OTP & Challenge
    CHALLENGE_EXPIRED(HttpStatus.BAD_REQUEST, "Mã OTP đã hết hạn hoặc không tồn tại. Vui lòng thử lại."),
    INVALID_OTP(HttpStatus.BAD_REQUEST, "Mã OTP không chính xác."),
    OTP_MAX_ATTEMPTS(HttpStatus.TOO_MANY_REQUESTS, "Bạn đã nhập sai OTP quá số lần cho phép. Vui lòng thử lại sau."),
    OTP_RATE_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "Bạn đã yêu cầu OTP quá giới hạn cho phép trong 1 giờ. Vui lòng thử lại sau."),
    INVALID_PIN_CODE(HttpStatus.BAD_REQUEST, "Mã PIN Smart OTP không chính xác."),
    PIN_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "Bạn đã nhập sai mã PIN Smart OTP quá số lần cho phép. Vui lòng thử lại sau ít phút."),
    TRANSFER_CODE_NOT_READY(HttpStatus.BAD_REQUEST, "Chưa có mã cấp thiết bị từ thiết bị cũ hoặc mã đã hết hạn. Vui lòng tạo mã trên thiết bị cũ."),
    INVALID_TRANSFER_CODE(HttpStatus.BAD_REQUEST, "Mã xác thực từ thiết bị cũ không chính xác."),

    // Keycloak Integration
    KEYCLOAK_TOKEN_ERROR(HttpStatus.BAD_GATEWAY, "Không thể khởi tạo phiên đăng nhập, vui lòng thử lại sau"),
    KEYCLOAK_CLIENT_CREDENTIALS_FAILED(HttpStatus.BAD_GATEWAY, "Hệ thống xác thực đang gặp sự cố cấu hình, vui lòng thử lại sau"),
    KEYCLOAK_CLIENT_CONFIG_ERROR(HttpStatus.BAD_GATEWAY, "Dịch vụ đăng nhập hiện chưa sẵn sàng, vui lòng thử lại sau"),
    KEYCLOAK_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "Không thể kết nối tới hệ thống xác thực, vui lòng thử lại sau"),
    KEYCLOAK_USER_CREATE_ERROR(HttpStatus.BAD_GATEWAY, "Không thể hoàn tất khởi tạo tài khoản, vui lòng thử lại sau"),
    KEYCLOAK_ROLE_NOT_FOUND(HttpStatus.BAD_GATEWAY, "Hệ thống chưa thể thiết lập quyền tài khoản, vui lòng thử lại sau"),
    KEYCLOAK_VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Thông tin tài khoản không đáp ứng chính sách bảo mật"),
    KEYCLOAK_FORBIDDEN(HttpStatus.BAD_GATEWAY, "Hệ thống không đủ quyền xử lý yêu cầu tài khoản lúc này"),
    KEYCLOAK_ADMIN_ERROR(HttpStatus.BAD_GATEWAY, "Hệ thống quản lý tài khoản đang tạm gián đoạn, vui lòng thử lại sau"),
    KEYCLOAK_AUTH_ERROR(HttpStatus.BAD_GATEWAY, "Xác thực tài khoản thất bại, vui lòng thử lại sau");

    private final HttpStatus status;
    private final String defaultMessage;

    public String code() {
        return name();
    }
}
