package com.shanchibank.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record GenerateTransferCodeRequest(
        @NotBlank(message = "Mã PIN Smart OTP không được để trống")
        @Pattern(regexp = "^\\d{6}$", message = "Mã PIN Smart OTP phải gồm đúng 6 chữ số")
        String pinCode
) {
}
