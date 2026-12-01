package com.shanchibank.dto.auth;

import jakarta.validation.constraints.NotBlank;

public record ResendChallengeRequest(
        @NotBlank(message = "Thiếu mã phiên xác thực")
        String challengeId
) {
}
