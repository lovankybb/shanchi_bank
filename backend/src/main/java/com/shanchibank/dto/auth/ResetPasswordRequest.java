package com.shanchibank.dto.auth;

import com.shanchibank.validation.ValidDigitsCode;
import com.shanchibank.validation.ValidPassword;
import jakarta.validation.constraints.NotBlank;

public record ResetPasswordRequest(
        @NotBlank(message = "{validation.challengeId.required}")
        String challengeId,

        @NotBlank(message = "{validation.otp.required}")
        @ValidDigitsCode(message = "{validation.otp.format}")
        String otp,

        @NotBlank(message = "{validation.newPassword.required}")
        @ValidPassword
        String newPassword
) {
}
