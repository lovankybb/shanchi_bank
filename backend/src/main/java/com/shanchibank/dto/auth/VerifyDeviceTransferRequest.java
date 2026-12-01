package com.shanchibank.dto.auth;

import com.shanchibank.validation.ValidDigitsCode;
import jakarta.validation.constraints.NotBlank;

public record VerifyDeviceTransferRequest(
        @NotBlank(message = "{validation.transferChallengeId.required}")
        String transferChallengeId,

        @NotBlank(message = "{validation.transferCode.required}")
        @ValidDigitsCode(message = "{validation.transferCode.format}")
        String transferCode
) {
}
