package com.shanchibank.dto.auth;

public record DeviceTransferChallengeDto(
        String transferChallengeId,
        long expiresInSeconds,
        String currentDeviceName,
        String newDeviceName
) {
}
