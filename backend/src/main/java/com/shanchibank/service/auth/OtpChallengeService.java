package com.shanchibank.service.auth;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shanchibank.config.AppProperties;
import com.shanchibank.exception.ApiException;
import com.shanchibank.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;

@Slf4j
@Service
@RequiredArgsConstructor
public class OtpChallengeService {

    private static final String REGISTER_VERIFY_PREFIX = "register_verify:";
    private static final String DEVICE_SWITCH_CONFIRM_PREFIX = "device_switch_confirm:";
    private static final String DEVICE_VERIFY_PREFIX = "device_verify:";
    private static final String PWD_RESET_PREFIX = "pwd_reset:";
    private static final String OTP_RATE_PREFIX = "otp_rate:";
    private static final String LOGIN_FAIL_PREFIX = "login_fail:";
    private static final String REVOKED_SESSION_PREFIX = "revoked_sid:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties appProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    private interface OtpPayload {
        String phoneNumber();
        String otpHash();
        int attempts();
    }

    public record RegisterVerifyChallenge(
            String phoneNumber,
            String fullName,
            String rawPassword,
            String pinCodeHash,
            String deviceId,
            String deviceName,
            String accountNumber,
            String publicKey,
            String otpHash,
            int attempts
    ) implements OtpPayload {
        public RegisterVerifyChallenge withAttempts(int nextAttempts) {
            return new RegisterVerifyChallenge(
                    phoneNumber, fullName, rawPassword, pinCodeHash, deviceId, deviceName,
                    accountNumber, publicKey, otpHash, nextAttempts
            );
        }

        public RegisterVerifyChallenge withNewOtp(String newOtpHash) {
            return new RegisterVerifyChallenge(
                    phoneNumber, fullName, rawPassword, pinCodeHash, deviceId, deviceName,
                    accountNumber, publicKey, newOtpHash, 0
            );
        }
    }

    public record DeviceVerifyChallenge(
            UUID userId,
            UUID keycloakId,
            String phoneNumber,
            String deviceId,
            String deviceName,
            String otpHash,
            String refreshToken,
            int attempts
    ) implements OtpPayload {
        public DeviceVerifyChallenge withAttempts(int nextAttempts) {
            return new DeviceVerifyChallenge(
                    userId, keycloakId, phoneNumber, deviceId, deviceName, otpHash, refreshToken, nextAttempts
            );
        }

        public DeviceVerifyChallenge withNewOtp(String newOtpHash) {
            return new DeviceVerifyChallenge(
                    userId, keycloakId, phoneNumber, deviceId, deviceName, newOtpHash, refreshToken, 0
            );
        }
    }

    public record PasswordResetChallenge(
            UUID keycloakId,
            String phoneNumber,
            String otpHash,
            int attempts
    ) implements OtpPayload {
        public PasswordResetChallenge withAttempts(int nextAttempts) {
            return new PasswordResetChallenge(keycloakId, phoneNumber, otpHash, nextAttempts);
        }
    }

    public record CreatedChallenge(
            String challengeId,
            String rawOtp,
            long expiresInSeconds
    ) {
    }

    public record DeviceSwitchPending(
            UUID userId,
            UUID keycloakId,
            String phoneNumber,
            String deviceId,
            String deviceName,
            String refreshToken,
            String currentDeviceId,
            String currentDeviceName,
            String currentDeviceLastSignedInIso
    ) {
    }

    public record CreatedDeviceSwitchPending(
            String confirmationId,
            long expiresInSeconds
    ) {
    }

    public void assertLoginNotLocked(String phoneNumber) {
        String key = LOGIN_FAIL_PREFIX + phoneNumber;
        String value = redisTemplate.opsForValue().get(key);
        if (value == null) {
            return;
        }
        try {
            int failures = Integer.parseInt(value);
            if (failures >= appProperties.getLogin().getMaxFailedAttempts()) {
                throw new ApiException(ErrorCode.LOGIN_RATE_LIMITED);
            }
        } catch (NumberFormatException ignored) {
            redisTemplate.delete(key);
        }
    }

    public void recordLoginFailure(String phoneNumber) {
        String key = LOGIN_FAIL_PREFIX + phoneNumber;
        Long failures = redisTemplate.opsForValue().increment(key);
        Long ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        if (failures != null && (failures == 1L || ttl == null || ttl < 0)) {
            redisTemplate.expire(key, Duration.ofSeconds(appProperties.getLogin().getLockoutSeconds()));
        }
    }

    public void clearLoginFailures(String phoneNumber) {
        redisTemplate.delete(LOGIN_FAIL_PREFIX + phoneNumber);
    }

    public CreatedChallenge createRegisterChallenge(
            String phoneNumber,
            String fullName,
            String rawPassword,
            String pinCodeHash,
            String deviceId,
            String deviceName,
            String accountNumber,
            String publicKey
    ) {
        return createChallenge(
                REGISTER_VERIFY_PREFIX,
                "REGISTER",
                phoneNumber,
                otpHash -> new RegisterVerifyChallenge(
                        phoneNumber, fullName, rawPassword, pinCodeHash, deviceId, deviceName,
                        accountNumber, publicKey, otpHash, 0
                )
        );
    }

    public CreatedChallenge resendRegisterChallenge(String challengeId) {
        return resendChallenge(
                REGISTER_VERIFY_PREFIX,
                "REGISTER_RESEND",
                challengeId,
                RegisterVerifyChallenge.class,
                (existing, newOtpHash) -> existing.withNewOtp(newOtpHash),
                "Phiên đăng ký đã hết hạn. Vui lòng điền lại thông tin đăng ký."
        );
    }

    public RegisterVerifyChallenge verifyRegisterChallenge(String challengeId, String rawOtp) {
        return verifyChallenge(
                REGISTER_VERIFY_PREFIX,
                challengeId,
                rawOtp,
                RegisterVerifyChallenge.class,
                RegisterVerifyChallenge::withAttempts,
                null,
                "Mã OTP đăng ký đã hết hạn hoặc không tồn tại. Vui lòng đăng ký lại.",
                "Bạn đã nhập sai OTP quá số lần cho phép. Vui lòng đăng ký lại."
        );
    }

    public CreatedDeviceSwitchPending createDeviceSwitchPending(
            UUID userId,
            UUID keycloakId,
            String phoneNumber,
            String deviceId,
            String deviceName,
            String refreshToken,
            String currentDeviceId,
            String currentDeviceName,
            String currentDeviceLastSignedInIso
    ) {
        String confirmationId = UUID.randomUUID().toString();
        long ttl = appProperties.getOtp().getTtlSeconds();
        DeviceSwitchPending payload = new DeviceSwitchPending(
                userId,
                keycloakId,
                phoneNumber,
                deviceId,
                deviceName,
                refreshToken,
                currentDeviceId,
                currentDeviceName,
                currentDeviceLastSignedInIso
        );
        saveJson(DEVICE_SWITCH_CONFIRM_PREFIX + confirmationId, payload, ttl);
        return new CreatedDeviceSwitchPending(confirmationId, ttl);
    }

    public DeviceSwitchPending consumeDeviceSwitchPending(String confirmationId) {
        return popDeviceSwitchPending(confirmationId)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.CHALLENGE_EXPIRED,
                        "Phiên xác nhận đổi thiết bị đã hết hạn hoặc không tồn tại. Vui lòng đăng nhập lại."
                ));
    }

    public Optional<DeviceSwitchPending> popDeviceSwitchPendingQuietly(String confirmationId) {
        return popDeviceSwitchPending(confirmationId);
    }

    public void markSessionsRevoked(Collection<String> sessionIds, long ttlSeconds) {
        if (sessionIds == null || sessionIds.isEmpty()) {
            return;
        }
        long effectiveTtl = Math.max(ttlSeconds, 60L);
        for (String sessionId : sessionIds) {
            if (sessionId != null && !sessionId.isBlank()) {
                redisTemplate.opsForValue().set(REVOKED_SESSION_PREFIX + sessionId, "1", Duration.ofSeconds(effectiveTtl));
            }
        }
    }

    public boolean isSessionRevoked(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return false;
        }
        return redisTemplate.opsForValue().get(REVOKED_SESSION_PREFIX + sessionId) != null;
    }

    private Optional<DeviceSwitchPending> popDeviceSwitchPending(String confirmationId) {
        String key = DEVICE_SWITCH_CONFIRM_PREFIX + confirmationId;
        Optional<DeviceSwitchPending> existing = readJson(key, DeviceSwitchPending.class);
        if (existing.isEmpty()) {
            return Optional.empty();
        }
        if (!Boolean.TRUE.equals(redisTemplate.delete(key))) {
            return Optional.empty();
        }
        return existing;
    }

    public CreatedChallenge createDeviceVerifyChallenge(
            UUID userId,
            UUID keycloakId,
            String phoneNumber,
            String deviceId,
            String deviceName,
            String refreshToken,
            String purpose
    ) {
        return createChallenge(
                DEVICE_VERIFY_PREFIX,
                purpose,
                phoneNumber,
                otpHash -> new DeviceVerifyChallenge(
                        userId, keycloakId, phoneNumber, deviceId, deviceName, otpHash, refreshToken, 0
                )
        );
    }

    public CreatedChallenge resendDeviceChallenge(String challengeId) {
        return resendChallenge(
                DEVICE_VERIFY_PREFIX,
                "LOGIN_RESEND",
                challengeId,
                DeviceVerifyChallenge.class,
                (existing, newOtpHash) -> existing.withNewOtp(newOtpHash),
                "Phiên xác thực đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
        );
    }

    public DeviceVerifyChallenge verifyDeviceChallenge(
            String challengeId,
            String rawOtp,
            Consumer<String> onRevokeRefreshToken
    ) {
        return verifyChallenge(
                DEVICE_VERIFY_PREFIX,
                challengeId,
                rawOtp,
                DeviceVerifyChallenge.class,
                DeviceVerifyChallenge::withAttempts,
                c -> {
                    if (onRevokeRefreshToken != null) {
                        onRevokeRefreshToken.accept(c.refreshToken());
                    }
                },
                "Mã OTP đã hết hạn hoặc không tồn tại. Vui lòng đăng nhập lại.",
                "Bạn đã nhập sai OTP quá số lần cho phép. Vui lòng đăng nhập lại."
        );
    }

    public CreatedChallenge createPasswordResetChallenge(UUID keycloakId, String phoneNumber) {
        return createChallenge(
                PWD_RESET_PREFIX,
                "PASSWORD_RESET",
                phoneNumber,
                otpHash -> new PasswordResetChallenge(keycloakId, phoneNumber, otpHash, 0)
        );
    }

    public PasswordResetChallenge verifyPasswordResetChallenge(String challengeId, String rawOtp) {
        return verifyChallenge(
                PWD_RESET_PREFIX,
                challengeId,
                rawOtp,
                PasswordResetChallenge.class,
                PasswordResetChallenge::withAttempts,
                null,
                "Mã OTP đặt lại mật khẩu đã hết hạn hoặc không hợp lệ.",
                "Bạn đã nhập sai OTP quá số lần cho phép. Vui lòng yêu cầu mã mới."
        );
    }

    private <T extends OtpPayload> CreatedChallenge createChallenge(
            String prefix,
            String purpose,
            String phoneNumber,
            Function<String, T> payloadFactory
    ) {
        assertAndIncrementOtpRate(phoneNumber);
        String rawOtp = generateSixDigitOtp();
        String challengeId = UUID.randomUUID().toString();
        long ttl = appProperties.getOtp().getTtlSeconds();

        T payload = payloadFactory.apply(passwordEncoder.encode(rawOtp));
        saveJson(prefix + challengeId, payload, ttl);
        logOtpSmsMock(purpose, phoneNumber, rawOtp, challengeId, ttl);
        return new CreatedChallenge(challengeId, rawOtp, ttl);
    }

    private <T extends OtpPayload> CreatedChallenge resendChallenge(
            String prefix,
            String purpose,
            String challengeId,
            Class<T> type,
            java.util.function.BiFunction<T, String, T> updater,
            String expiredMessage
    ) {
        String key = prefix + challengeId;
        T existing = readJson(key, type)
                .orElseThrow(() -> new ApiException(ErrorCode.CHALLENGE_EXPIRED, expiredMessage));

        assertAndIncrementOtpRate(existing.phoneNumber());
        String rawOtp = generateSixDigitOtp();
        long ttl = appProperties.getOtp().getTtlSeconds();
        T updated = updater.apply(existing, passwordEncoder.encode(rawOtp));
        saveJson(key, updated, ttl);
        logOtpSmsMock(purpose, existing.phoneNumber(), rawOtp, challengeId, ttl);
        return new CreatedChallenge(challengeId, rawOtp, ttl);
    }

    private <T extends OtpPayload> T verifyChallenge(
            String prefix,
            String challengeId,
            String rawOtp,
            Class<T> type,
            java.util.function.BiFunction<T, Integer, T> attemptsUpdater,
            Consumer<T> onMaxAttempts,
            String expiredMessage,
            String maxAttemptsMessage
    ) {
        String key = prefix + challengeId;
        T challenge = readJson(key, type)
                .orElseThrow(() -> new ApiException(ErrorCode.CHALLENGE_EXPIRED, expiredMessage));

        int nextAttempts = challenge.attempts() + 1;
        int maxAttempts = appProperties.getOtp().getMaxVerifyAttempts();
        if (nextAttempts > maxAttempts) {
            redisTemplate.delete(key);
            if (onMaxAttempts != null) {
                onMaxAttempts.accept(challenge);
            }
            throw new ApiException(ErrorCode.OTP_MAX_ATTEMPTS, maxAttemptsMessage);
        }

        if (!passwordEncoder.matches(rawOtp, challenge.otpHash())) {
            if (nextAttempts == maxAttempts) {
                redisTemplate.delete(key);
                if (onMaxAttempts != null) {
                    onMaxAttempts.accept(challenge);
                }
                throw new ApiException(ErrorCode.OTP_MAX_ATTEMPTS, maxAttemptsMessage);
            }
            long remainingTtl = remainingTtlOrDefault(key);
            saveJson(key, attemptsUpdater.apply(challenge, nextAttempts), remainingTtl);
            int remaining = maxAttempts - nextAttempts;
            throw new ApiException(
                    ErrorCode.INVALID_OTP,
                    "Mã OTP không chính xác. Còn " + remaining + " lần thử."
            );
        }

        redisTemplate.delete(key);
        return challenge;
    }

    private void logOtpSmsMock(String purpose, String phoneNumber, String rawOtp, String challengeId, long ttlSeconds) {
        log.info("============================================================");
        log.info("[OTP-SMS] purpose={} | phone={} | otp={} | challengeId={} | ttl={}s",
                purpose, phoneNumber, rawOtp, challengeId, ttlSeconds);
        log.info("============================================================");
    }

    private void assertAndIncrementOtpRate(String phoneNumber) {
        String key = OTP_RATE_PREFIX + phoneNumber;
        Long count = redisTemplate.opsForValue().increment(key);
        Long ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        if (count != null && (count == 1L || ttl == null || ttl < 0)) {
            redisTemplate.expire(key, Duration.ofHours(1));
        }
        if (count != null && count > appProperties.getOtp().getHourlyRateLimit()) {
            throw new ApiException(
                    ErrorCode.OTP_RATE_LIMIT_EXCEEDED,
                    "Bạn đã yêu cầu OTP quá " + appProperties.getOtp().getHourlyRateLimit() + " lần trong 1 giờ. Vui lòng thử lại sau."
            );
        }
    }

    private long remainingTtlOrDefault(String key) {
        Long ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        return (ttl != null && ttl > 0) ? ttl : appProperties.getOtp().getTtlSeconds();
    }

    private String generateSixDigitOtp() {
        int code = secureRandom.nextInt(1_000_000);
        return String.format("%06d", code);
    }

    private void saveJson(String key, Object value, long ttlSeconds) {
        try {
            String json = objectMapper.writeValueAsString(value);
            redisTemplate.opsForValue().set(key, json, Duration.ofSeconds(ttlSeconds));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize challenge JSON", ex);
        }
    }

    private <T> Optional<T> readJson(String key, Class<T> type) {
        String raw = redisTemplate.opsForValue().get(key);
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(raw, type));
        } catch (JsonProcessingException ex) {
            log.warn("Corrupted challenge payload at key={}, deleting", key, ex);
            redisTemplate.delete(key);
            return Optional.empty();
        }
    }
}
