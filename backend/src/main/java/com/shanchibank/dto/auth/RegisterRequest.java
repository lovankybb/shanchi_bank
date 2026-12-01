package com.shanchibank.dto.auth;

import com.shanchibank.validation.PhoneNumberValidator;
import com.shanchibank.validation.ValidPhoneNumber;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Số điện thoại không được để trống")
        @ValidPhoneNumber
        String phoneNumber,

        @NotBlank(message = "Họ và tên không được để trống")
        @Size(min = 2, max = 100, message = "Họ và tên phải từ 2 đến 100 ký tự")
        String fullName,

        @NotBlank(message = "Mật khẩu không được để trống")
        @Pattern(
                regexp = "^(?=.*\\d)(?=.*[a-z])(?=.*[A-Z])(?=.*[\\W_]).{8,128}$",
                message = "Mật khẩu tối thiểu 8 ký tự, gồm chữ hoa, chữ thường, số và ký tự đặc biệt"
        )
        String password,

        @NotBlank(message = "Mã PIN Smart OTP không được để trống")
        @Pattern(regexp = "^\\d{6}$", message = "Mã PIN Smart OTP phải gồm đúng 6 chữ số")
        String pinCode,

        @NotBlank(message = "Thiếu thông tin định danh thiết bị")
        @Size(min = 4, max = 100, message = "Mã định danh thiết bị phải từ 4 đến 100 ký tự")
        String deviceId,

        @Size(max = 100, message = "Tên thiết bị tối đa 100 ký tự")
        String deviceName,

        @Pattern(
                regexp = "^$|^[A-Za-z0-9]{6,30}$",
                message = "Số tài khoản phải từ 6 đến 30 ký tự chữ hoặc số"
        )
        String accountNumber,

        String publicKey
) {
    public RegisterRequest {
        phoneNumber = PhoneNumberValidator.normalize(phoneNumber);
    }
}
