package com.shanchibank.dto.auth;

import com.shanchibank.validation.PhoneNumberValidator;
import com.shanchibank.validation.ValidPhoneNumber;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "{validation.phoneNumber.required}")
        @ValidPhoneNumber
        String phoneNumber,

        @NotBlank(message = "{validation.password.required}")
        String password,

        @NotBlank(message = "{validation.deviceId.required}")
        @Size(min = 4, max = 100, message = "{validation.deviceId.size}")
        String deviceId,

        @Size(max = 100, message = "{validation.deviceName.size}")
        String deviceName
) {
    public LoginRequest {
        phoneNumber = PhoneNumberValidator.normalize(phoneNumber);
    }
}
