package com.shanchibank.dto.auth;

import java.time.Instant;

public record DeviceTransferCodeDto(
        String code,
        long expiresInSeconds,
        Instant expiresAt
) {
}
