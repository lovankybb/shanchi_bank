package com.shanchibank.dto.auth;

import com.shanchibank.validation.PhoneNumberValidator;
import com.shanchibank.validation.ValidPhoneNumber;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "Số điện thoại không được để trống")
        @ValidPhoneNumber
        String phoneNumber,

        @NotBlank(message = "Mật khẩu không được để trống")
        String password,

        @NotBlank(message = "Thiếu thông tin định danh thiết bị")
        @Size(min = 4, max = 100, message = "Mã định danh thiết bị phải từ 4 đến 100 ký tự")
        String deviceId,

        @Size(max = 100, message = "Tên thiết bị tối đa 100 ký tự")
        String deviceName
) {
    public LoginRequest {
        phoneNumber = PhoneNumberValidator.normalize(phoneNumber);
    }
}
