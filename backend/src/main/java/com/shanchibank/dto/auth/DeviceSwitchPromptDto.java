package com.shanchibank.dto.auth;

import java.time.Instant;

public record DeviceSwitchPromptDto(
        String confirmationId,
        long expiresInSeconds,
        DeviceInfo currentDevice,
        DeviceInfo newDevice
) {
    public record DeviceInfo(
            String deviceName,
            Instant lastSignedInAt
    ) {
    }
}
