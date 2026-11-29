package com.shanchibank.dto.auth;

import java.util.List;
import java.util.UUID;

public record UserSummaryDto(
        UUID id,
        UUID keycloakId,
        String phoneNumber,
        String fullName,
        String status,
        int kycLevel,
        boolean nfcVerified,
        List<String> roles
) {
}
