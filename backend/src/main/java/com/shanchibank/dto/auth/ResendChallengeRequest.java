package com.shanchibank.dto.auth;

import jakarta.validation.constraints.NotBlank;

public record ResendChallengeRequest(
        @NotBlank(message = "{validation.challengeId.required}")
        String challengeId
) {
}
