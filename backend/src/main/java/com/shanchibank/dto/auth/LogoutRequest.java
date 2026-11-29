package com.shanchibank.dto.auth;

import jakarta.validation.constraints.NotBlank;

public record LogoutRequest(
        @NotBlank(message = "Thiếu refreshToken")
        String refreshToken
) {
}
