package com.shanchibank.dto.auth;

import jakarta.validation.constraints.NotBlank;

public record CancelDeviceTransferRequest(
        @NotBlank(message = "Thiếu mã phiên chuyển đổi thiết bị")
        String transferChallengeId
) {
}
