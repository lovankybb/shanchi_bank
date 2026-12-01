package com.shanchibank.dto.auth;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuthResponse(
        String status,
        String message,
        String tokenType,
        String accessToken,
        String refreshToken,
        Long expiresIn,
        Long refreshExpiresIn,
        UserSummaryDto user,
        List<AccountDto> accounts,
        List<DeviceDto> devices,
        ChallengeDto challenge,
        DeviceSwitchPromptDto deviceSwitch,
        DeviceTransferChallengeDto deviceTransfer,
        PendingTransferNoticeDto pendingTransfer
) {
}
