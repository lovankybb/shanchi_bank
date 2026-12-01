package com.shanchibank.dto.auth;

import com.shanchibank.validation.ValidDigitsCode;
import jakarta.validation.constraints.NotBlank;

public record GenerateTransferCodeRequest(
        @NotBlank(message = "{validation.pinCode.required}")
        @ValidDigitsCode(message = "{validation.pinCode.format}")
        String pinCode
) {
}
