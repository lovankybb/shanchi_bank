package com.shanchibank.dto.auth;

import jakarta.validation.constraints.NotBlank;

public record RefreshTokenRequest(
        @NotBlank(message = "Thiếu refreshToken")
        String refreshToken
) {
}
