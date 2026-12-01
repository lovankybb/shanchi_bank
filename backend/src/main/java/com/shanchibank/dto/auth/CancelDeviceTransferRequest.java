package com.shanchibank.dto.auth;

import jakarta.validation.constraints.NotBlank;

public record CancelDeviceTransferRequest(
        @NotBlank(message = "{validation.transferChallengeId.required}")
        String transferChallengeId
) {
}
