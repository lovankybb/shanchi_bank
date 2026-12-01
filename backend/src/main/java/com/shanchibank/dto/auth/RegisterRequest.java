package com.shanchibank.dto.auth;

import com.shanchibank.validation.PhoneNumberValidator;
import com.shanchibank.validation.ValidDigitsCode;
import com.shanchibank.validation.ValidPassword;
import com.shanchibank.validation.ValidPhoneNumber;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "{validation.phoneNumber.required}")
        @ValidPhoneNumber
        String phoneNumber,

        @NotBlank(message = "{validation.fullName.required}")
        @Size(min = 2, max = 100, message = "{validation.fullName.size}")
        String fullName,

        @NotBlank(message = "{validation.password.required}")
        @ValidPassword
        String password,

        @NotBlank(message = "{validation.pinCode.required}")
        @ValidDigitsCode(message = "{validation.pinCode.format}")
        String pinCode,

        @NotBlank(message = "{validation.deviceId.required}")
        @Size(min = 4, max = 100, message = "{validation.deviceId.size}")
        String deviceId,

        @Size(max = 100, message = "{validation.deviceName.size}")
        String deviceName,

        @ValidDigitsCode(length = 10, message = "{validation.accountNumber.format}")
        String accountNumber,

        String publicKey
) {
    public RegisterRequest {
        phoneNumber = PhoneNumberValidator.normalize(phoneNumber);
        accountNumber = (accountNumber != null && !accountNumber.isBlank()) ? accountNumber.trim() : null;
    }
}
