package com.shanchibank.dto.auth;

import jakarta.validation.constraints.NotBlank;

public record DeviceSwitchConfirmationRequest(
        @NotBlank(message = "Thiếu mã xác nhận đổi thiết bị")
        String confirmationId
) {
}
