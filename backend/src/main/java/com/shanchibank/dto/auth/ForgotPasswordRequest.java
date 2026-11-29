package com.shanchibank.dto.auth;

import com.shanchibank.validation.PhoneNumberValidator;
import com.shanchibank.validation.ValidPhoneNumber;
import jakarta.validation.constraints.NotBlank;

public record ForgotPasswordRequest(
        @NotBlank(message = "Số điện thoại không được để trống")
        @ValidPhoneNumber
        String phoneNumber
) {
    public ForgotPasswordRequest {
        phoneNumber = PhoneNumberValidator.normalize(phoneNumber);
    }
}
