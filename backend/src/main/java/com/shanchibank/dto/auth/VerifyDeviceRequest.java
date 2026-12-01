package com.shanchibank.dto.auth;

import com.shanchibank.validation.ValidDigitsCode;
import jakarta.validation.constraints.NotBlank;

public record VerifyDeviceRequest(
        @NotBlank(message = "{validation.challengeId.required}")
        String challengeId,

        @NotBlank(message = "{validation.otp.required}")
        @ValidDigitsCode(message = "{validation.otp.format}")
        String otp
) {
}
