package com.shanchibank.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record VerifyDeviceTransferRequest(
        @NotBlank(message = "Thiếu mã phiên chuyển đổi thiết bị")
        String transferChallengeId,

        @NotBlank(message = "Mã xác thực từ thiết bị cũ không được để trống")
        @Pattern(regexp = "^\\d{6}$", message = "Mã xác thực phải gồm đúng 6 chữ số")
        String transferCode
) {
}
