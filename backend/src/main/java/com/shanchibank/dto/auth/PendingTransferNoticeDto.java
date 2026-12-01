package com.shanchibank.dto.auth;

import java.time.Instant;

public record PendingTransferNoticeDto(
        String newDeviceName,
        Instant requestedAt,
        long expiresInSeconds
) {
}
