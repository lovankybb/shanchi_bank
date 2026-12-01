package com.shanchibank.dto.auth;

import jakarta.validation.constraints.NotBlank;

public record LogoutRequest(
        @NotBlank(message = "Thiếu thông tin phiên đăng nhập")
        String refreshToken
) {
}
