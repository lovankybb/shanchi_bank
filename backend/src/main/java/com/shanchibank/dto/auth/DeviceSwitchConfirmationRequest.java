package com.shanchibank.dto.auth;

import jakarta.validation.constraints.NotBlank;

public record DeviceSwitchConfirmationRequest(
        @NotBlank(message = "{validation.confirmationId.required}")
        String confirmationId
) {
}
