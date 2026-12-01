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
import java.time.Instant;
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
    private static final String DEVICE_TRANSFER_VERIFY_PREFIX = "device_transfer_verify:";
    private static final String DEVICE_TRANSFER_CODE_PREFIX = "device_transfer_code:";
    private static final String PENDING_TRANSFER_NOTICE_PREFIX = "pending_transfer_notice:";
    private static final String PWD_RESET_PREFIX = "pwd_reset:";
    private static final String OTP_RATE_PREFIX = "otp_rate:";
    private static final String LOGIN_FAIL_PREFIX = "login_fail:";
    private static final String PIN_FAIL_PREFIX = "pin_fail:";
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
            boolean requiresOldDeviceCode,
            int attempts
    ) implements OtpPayload {
        public DeviceVerifyChallenge(
                UUID userId,
                UUID keycloakId,
                String phoneNumber,
                String deviceId,
                String deviceName,
                String otpHash,
                String refreshToken,
                int attempts
        ) {
            this(userId, keycloakId, phoneNumber, deviceId, deviceName, otpHash, refreshToken, false, attempts);
        }

        public DeviceVerifyChallenge withAttempts(int nextAttempts) {
            return new DeviceVerifyChallenge(
                    userId, keycloakId, phoneNumber, deviceId, deviceName, otpHash, refreshToken, requiresOldDeviceCode, nextAttempts
            );
        }

        public DeviceVerifyChallenge withNewOtp(String newOtpHash) {
            return new DeviceVerifyChallenge(
                    userId, keycloakId, phoneNumber, deviceId, deviceName, newOtpHash, refreshToken, requiresOldDeviceCode, 0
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

    public record OldDeviceTransferCode(
            String codeHash,
            String issuedByDeviceId,
            String expiresAtIso
    ) {
    }

    public record CreatedOldDeviceTransferCode(
            String rawCode,
            long expiresInSeconds,
            Instant expiresAt
    ) {
    }

    public record DeviceTransferVerifyChallenge(
            UUID userId,
            UUID keycloakId,
            String phoneNumber,
            String deviceId,
            String deviceName,
            String refreshToken,
            String currentDeviceName,
            int attempts
    ) {
        public DeviceTransferVerifyChallenge withAttempts(int nextAttempts) {
            return new DeviceTransferVerifyChallenge(
                    userId, keycloakId, phoneNumber, deviceId, deviceName, refreshToken, currentDeviceName, nextAttempts
            );
        }
    }

    public record CreatedDeviceTransferChallenge(
            String transferChallengeId,
            long expiresInSeconds,
            String currentDeviceName,
            String newDeviceName
    ) {
    }

    public record PendingTransferNotice(
            String newDeviceName,
            String requestedAtIso
    ) {
    }

    public record ActivePendingTransferNotice(
            String newDeviceName,
            Instant requestedAt,
            long expiresInSeconds
    ) {
    }

    public void assertLoginNotLocked(String phoneNumber) {
        assertNotLocked(
                LOGIN_FAIL_PREFIX + phoneNumber,
                appProperties.getLogin().getMaxFailedAttempts(),
                ErrorCode.LOGIN_RATE_LIMITED
        );
    }

    public void recordLoginFailure(String phoneNumber) {
        recordFailure(LOGIN_FAIL_PREFIX + phoneNumber, appProperties.getLogin().getLockoutSeconds());
    }

    public void clearLoginFailures(String phoneNumber) {
        redisTemplate.delete(LOGIN_FAIL_PREFIX + phoneNumber);
    }

    public void assertPinNotLocked(UUID userId) {
        assertNotLocked(
                PIN_FAIL_PREFIX + userId,
                appProperties.getOtp().getMaxVerifyAttempts(),
                ErrorCode.PIN_RATE_LIMITED
        );
    }

    public void recordPinFailure(UUID userId) {
        recordFailure(PIN_FAIL_PREFIX + userId, appProperties.getLogin().getLockoutSeconds());
    }

    public void clearPinFailures(UUID userId) {
        redisTemplate.delete(PIN_FAIL_PREFIX + userId);
    }

    private void assertNotLocked(String key, int maxAttempts, ErrorCode errorCode) {
        String value = redisTemplate.opsForValue().get(key);
        if (value == null) {
            return;
        }
        try {
            int failures = Integer.parseInt(value);
            if (failures >= maxAttempts) {
                throw new ApiException(errorCode);
            }
        } catch (NumberFormatException ignored) {
            redisTemplate.delete(key);
        }
    }

    private void recordFailure(String key, long lockoutSeconds) {
        Long failures = redisTemplate.opsForValue().increment(key);
        Long ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        if (failures != null && (failures == 1L || ttl == null || ttl < 0)) {
            redisTemplate.expire(key, Duration.ofSeconds(lockoutSeconds));
        }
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
        return popJson(DEVICE_SWITCH_CONFIRM_PREFIX + confirmationId, DeviceSwitchPending.class);
    }

    private <T> Optional<T> popJson(String key, Class<T> type) {
        Optional<T> existing = readJson(key, type);
        if (existing.isEmpty()) {
            return Optional.empty();
        }
        if (!Boolean.TRUE.equals(redisTemplate.delete(key))) {
            return Optional.empty();
        }
        return existing;
    }

    public CreatedOldDeviceTransferCode createOldDeviceTransferCode(UUID userId, String issuedByDeviceId) {
        String rawCode = generateSixDigitOtp();
        long ttl = appProperties.getOtp().getTtlSeconds();
        Instant expiresAt = Instant.now().plusSeconds(ttl);
        OldDeviceTransferCode payload = new OldDeviceTransferCode(
                passwordEncoder.encode(rawCode),
                issuedByDeviceId,
                expiresAt.toString()
        );
        saveJson(DEVICE_TRANSFER_CODE_PREFIX + userId, payload, ttl);
        log.info("Generated old-device transfer code for userId={} ttl={}s", userId, ttl);
        return new CreatedOldDeviceTransferCode(rawCode, ttl, expiresAt);
    }

    public CreatedDeviceTransferChallenge createDeviceTransferVerifyChallenge(
            UUID userId,
            UUID keycloakId,
            String phoneNumber,
            String deviceId,
            String deviceName,
            String refreshToken,
            String currentDeviceName
    ) {
        String transferChallengeId = UUID.randomUUID().toString();
        long ttl = appProperties.getOtp().getTtlSeconds();
        DeviceTransferVerifyChallenge payload = new DeviceTransferVerifyChallenge(
                userId,
                keycloakId,
                phoneNumber,
                deviceId,
                deviceName,
                refreshToken,
                currentDeviceName,
                0
        );
        saveJson(DEVICE_TRANSFER_VERIFY_PREFIX + transferChallengeId, payload, ttl);
        saveJson(
                PENDING_TRANSFER_NOTICE_PREFIX + userId,
                new PendingTransferNotice(deviceName, Instant.now().toString()),
                ttl
        );
        return new CreatedDeviceTransferChallenge(transferChallengeId, ttl, currentDeviceName, deviceName);
    }

    public DeviceTransferVerifyChallenge verifyOldDeviceTransferCode(
            String transferChallengeId,
            String rawCode,
            Consumer<String> onAbortRefreshToken
    ) {
        String verifyKey = DEVICE_TRANSFER_VERIFY_PREFIX + transferChallengeId;
        DeviceTransferVerifyChallenge verifyChallenge = readJson(verifyKey, DeviceTransferVerifyChallenge.class)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.CHALLENGE_EXPIRED,
                        "Phiên chuyển đổi thiết bị đã hết hạn hoặc không tồn tại. Vui lòng đăng nhập lại."
                ));

        String codeKey = DEVICE_TRANSFER_CODE_PREFIX + verifyChallenge.userId();
        String noticeKey = PENDING_TRANSFER_NOTICE_PREFIX + verifyChallenge.userId();
        OldDeviceTransferCode codePayload = readJson(codeKey, OldDeviceTransferCode.class)
                .orElseThrow(() -> new ApiException(ErrorCode.TRANSFER_CODE_NOT_READY));

        int nextAttempts = verifyChallenge.attempts() + 1;
        int maxAttempts = appProperties.getOtp().getMaxVerifyAttempts();
        if (nextAttempts > maxAttempts) {
            throw abortTransferOnMaxAttempts(verifyKey, codeKey, noticeKey, verifyChallenge, onAbortRefreshToken);
        }

        if (!passwordEncoder.matches(rawCode, codePayload.codeHash())) {
            if (nextAttempts == maxAttempts) {
                throw abortTransferOnMaxAttempts(verifyKey, codeKey, noticeKey, verifyChallenge, onAbortRefreshToken);
            }
            long remainingTtl = remainingTtlOrDefault(verifyKey);
            saveJson(verifyKey, verifyChallenge.withAttempts(nextAttempts), remainingTtl);
            int remaining = maxAttempts - nextAttempts;
            throw new ApiException(
                    ErrorCode.INVALID_TRANSFER_CODE,
                    "Mã xác thực từ thiết bị cũ không chính xác. Còn " + remaining + " lần thử."
            );
        }

        if (!Boolean.TRUE.equals(redisTemplate.delete(verifyKey))) {
            throw new ApiException(
                    ErrorCode.CHALLENGE_EXPIRED,
                    "Phiên chuyển đổi thiết bị đã hết hạn hoặc đã được xử lý. Vui lòng đăng nhập lại."
            );
        }
        redisTemplate.delete(codeKey);
        redisTemplate.delete(noticeKey);
        return verifyChallenge;
    }

    private ApiException abortTransferOnMaxAttempts(
            String verifyKey,
            String codeKey,
            String noticeKey,
            DeviceTransferVerifyChallenge verifyChallenge,
            Consumer<String> onAbortRefreshToken
    ) {
        redisTemplate.delete(verifyKey);
        redisTemplate.delete(codeKey);
        redisTemplate.delete(noticeKey);
        if (onAbortRefreshToken != null) {
            onAbortRefreshToken.accept(verifyChallenge.refreshToken());
        }
        return new ApiException(
                ErrorCode.OTP_MAX_ATTEMPTS,
                "Bạn đã nhập sai mã xác thực từ thiết bị cũ quá số lần cho phép. Vui lòng đăng nhập lại."
        );
    }

    public Optional<DeviceTransferVerifyChallenge> cancelDeviceTransferVerifyQuietly(String transferChallengeId) {
        Optional<DeviceTransferVerifyChallenge> popped =
                popJson(DEVICE_TRANSFER_VERIFY_PREFIX + transferChallengeId, DeviceTransferVerifyChallenge.class);
        popped.ifPresent(p -> redisTemplate.delete(PENDING_TRANSFER_NOTICE_PREFIX + p.userId()));
        return popped;
    }

    public Optional<ActivePendingTransferNotice> getPendingTransferNotice(UUID userId) {
        String key = PENDING_TRANSFER_NOTICE_PREFIX + userId;
        Optional<PendingTransferNotice> notice = readJson(key, PendingTransferNotice.class);
        if (notice.isEmpty()) {
            return Optional.empty();
        }
        long ttl = remainingTtlOrDefault(key);
        Instant requestedAt = null;
        if (notice.get().requestedAtIso() != null && !notice.get().requestedAtIso().isBlank()) {
            try {
                requestedAt = Instant.parse(notice.get().requestedAtIso());
            } catch (Exception ignored) {
                requestedAt = null;
            }
        }
        return Optional.of(new ActivePendingTransferNotice(notice.get().newDeviceName(), requestedAt, ttl));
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
        return createDeviceVerifyChallenge(
                userId,
                keycloakId,
                phoneNumber,
                deviceId,
                deviceName,
                refreshToken,
                purpose,
                false
        );
    }

    public CreatedChallenge createDeviceVerifyChallenge(
            UUID userId,
            UUID keycloakId,
            String phoneNumber,
            String deviceId,
            String deviceName,
            String refreshToken,
            String purpose,
            boolean requiresOldDeviceCode
    ) {
        return createChallenge(
                DEVICE_VERIFY_PREFIX,
                purpose,
                phoneNumber,
                otpHash -> new DeviceVerifyChallenge(
                        userId,
                        keycloakId,
                        phoneNumber,
                        deviceId,
                        deviceName,
                        otpHash,
                        refreshToken,
                        requiresOldDeviceCode,
                        0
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
