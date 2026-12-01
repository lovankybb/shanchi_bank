package com.shanchibank.dto.auth;

import jakarta.validation.constraints.NotBlank;

public record LogoutRequest(
        @NotBlank(message = "{validation.refreshToken.required}")
        String refreshToken
) {
}
