package com.shanchibank.dto.auth;

import java.math.BigDecimal;
import java.time.Instant;

public record AccountDto(
        String accountNumber,
        String accountType,
        BigDecimal balance,
        String currency,
        String status,
        Instant createdAt
) {
}
