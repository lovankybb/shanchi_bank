package com.shanchibank.dto.auth;

import java.time.Instant;
import java.util.UUID;

public record DeviceDto(
        UUID id,
        String deviceId,
        String deviceName,
        boolean trusted,
        boolean currentDevice,
        Instant lastSignedInAt,
        Instant createdAt
) {
}
