package com.shanchibank.dto.auth;

public record ChallengeDto(
        String challengeId,
        String maskedPhone,
        long expiresInSeconds,
        String webOtpDomain,
        String devOtp
) {
}
