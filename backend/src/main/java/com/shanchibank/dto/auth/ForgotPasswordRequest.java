package com.shanchibank.dto.auth;

import com.shanchibank.validation.PhoneNumberValidator;
import com.shanchibank.validation.ValidPhoneNumber;
import jakarta.validation.constraints.NotBlank;

public record ForgotPasswordRequest(
        @NotBlank(message = "{validation.phoneNumber.required}")
        @ValidPhoneNumber
        String phoneNumber
) {
    public ForgotPasswordRequest {
        phoneNumber = PhoneNumberValidator.normalize(phoneNumber);
    }
}
