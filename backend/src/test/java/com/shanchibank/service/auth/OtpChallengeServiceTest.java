package com.shanchibank.service.auth;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shanchibank.config.AppProperties;
import com.shanchibank.exception.ApiException;
import com.shanchibank.exception.ErrorCode;
import com.shanchibank.i18n.MessageResolver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class OtpChallengeServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOps;

    private final Map<String, String> store = new ConcurrentHashMap<>();
    private ListAppender<ILoggingEvent> logAppender;
    private OtpChallengeService service;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOps);
        lenient().when(valueOps.increment(anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            long next = Long.parseLong(store.getOrDefault(key, "0")) + 1L;
            store.put(key, String.valueOf(next));
            return next;
        });
        lenient().when(redisTemplate.getExpire(anyString(), any())).thenReturn(300L);
        lenient().doAnswer(inv -> {
            store.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(valueOps).set(anyString(), anyString(), any(Duration.class));
        lenient().when(valueOps.get(anyString())).thenAnswer(inv -> store.get(inv.getArgument(0)));
        lenient().when(redisTemplate.delete(anyString())).thenAnswer(inv -> store.remove(inv.getArgument(0)) != null);

        Logger logger = (Logger) LoggerFactory.getLogger(OtpChallengeService.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        logger.addAppender(logAppender);

        AppProperties props = new AppProperties();
        service = new OtpChallengeService(redisTemplate, new ObjectMapper(), new BCryptPasswordEncoder(), props);
    }

    @AfterEach
    void tearDown() {
        Logger logger = (Logger) LoggerFactory.getLogger(OtpChallengeService.class);
        logger.detachAppender(logAppender);
    }

    @Test
    void registerChallengeLogsValidSixDigitOtpAndVerifiesSuccessfully() {
        OtpChallengeService.CreatedChallenge created = service.createRegisterChallenge(
                "0912345678",
                "Nguyen Van A",
                "StrongPass!1",
                "pin-hash",
                "web-1",
                "Chrome",
                "0912345678",
                null
        );

        assertThat(created.rawOtp()).matches("\\d{6}");
        assertThat(logAppender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(msg -> msg.contains("[OTP-SMS] purpose=REGISTER | phone=0912345678 | otp=" + created.rawOtp()));

        OtpChallengeService.RegisterVerifyChallenge verified =
                service.verifyRegisterChallenge(created.challengeId(), created.rawOtp());

        assertThat(verified.phoneNumber()).isEqualTo("0912345678");
        assertThat(verified.fullName()).isEqualTo("Nguyen Van A");
        assertThat(store).doesNotContainKey("register_verify:" + created.challengeId());
    }

    @Test
    void deviceLoginChallengeLogsOtpAndRevokesRefreshTokenOnMaxFailedAttempts() {
        UUID userId = UUID.randomUUID();
        UUID kcId = UUID.randomUUID();
        OtpChallengeService.CreatedChallenge created = service.createDeviceVerifyChallenge(
                userId, kcId, "0987654312", "dev-1", "Chrome", "refresh-secret", "LOGIN"
        );

        assertThat(logAppender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(msg -> msg.contains("[OTP-SMS] purpose=LOGIN | phone=0987654312 | otp=" + created.rawOtp()));

        String wrongOtp = "000000".equals(created.rawOtp()) ? "111111" : "000000";
        AtomicBoolean revoked = new AtomicBoolean(false);

        for (int i = 1; i <= 4; i++) {
            assertThatThrownBy(() -> service.verifyDeviceChallenge(created.challengeId(), wrongOtp, t -> revoked.set(true)))
                    .isInstanceOf(ApiException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.INVALID_OTP);
            assertThat(revoked).isFalse();
        }

        assertThatThrownBy(() -> service.verifyDeviceChallenge(created.challengeId(), wrongOtp, t -> revoked.set(true)))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.OTP_MAX_ATTEMPTS);
        assertThat(revoked).isTrue();
    }

    @Test
    void deviceSwitchPendingDoesNotGenerateOtpAndIsConsumedAtomically() {
        UUID userId = UUID.randomUUID();
        UUID kcId = UUID.randomUUID();

        OtpChallengeService.CreatedDeviceSwitchPending created = service.createDeviceSwitchPending(
                userId, kcId, "0987654312", "dev-new", "Safari", "ref-temp",
                "dev-old", "Chrome", "2026-11-30T06:00:00Z"
        );

        assertThat(logAppender.list).isEmpty();
        assertThat(store).doesNotContainKey("otp_rate:0987654312");

        OtpChallengeService.DeviceSwitchPending consumed = service.consumeDeviceSwitchPending(created.confirmationId());
        assertThat(consumed.deviceId()).isEqualTo("dev-new");
        assertThat(consumed.currentDeviceId()).isEqualTo("dev-old");
        assertThat(consumed.refreshToken()).isEqualTo("ref-temp");

        assertThatThrownBy(() -> service.consumeDeviceSwitchPending(created.confirmationId()))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CHALLENGE_EXPIRED);
    }

    @Test
    void popDeviceSwitchPendingQuietlyAndSessionRevocationTrackingWork() {
        OtpChallengeService.CreatedDeviceSwitchPending created = service.createDeviceSwitchPending(
                UUID.randomUUID(), UUID.randomUUID(), "0912345678",
                "dev-new", "Safari", "ref-temp", "dev-old", "Chrome", null
        );

        Optional<OtpChallengeService.DeviceSwitchPending> popped =
                service.popDeviceSwitchPendingQuietly(created.confirmationId());
        assertThat(popped).isPresent();
        assertThat(service.popDeviceSwitchPendingQuietly(created.confirmationId())).isEmpty();

        assertThat(service.isSessionRevoked("sid-old-1")).isFalse();
        service.markSessionsRevoked(List.of("sid-old-1", "sid-old-2"), 300L);
        assertThat(service.isSessionRevoked("sid-old-1")).isTrue();
        assertThat(service.isSessionRevoked("sid-old-2")).isTrue();
        assertThat(service.isSessionRevoked("sid-new")).isFalse();
    }

    @Test
    void oldDeviceTransferCodeNeverLogsSmsOtpAndValidatesWithoutBurningAttemptBeforeCodeExists() {
        UUID userId = UUID.randomUUID();
        UUID kcId = UUID.randomUUID();
        OtpChallengeService.CreatedDeviceTransferChallenge transfer = service.createDeviceTransferVerifyChallenge(
                userId, kcId, "0912345678", "dev-new", "Safari", "ref-temp", "Chrome"
        );

        assertThat(service.getPendingTransferNotice(userId)).isPresent();
        assertThatThrownBy(() -> service.verifyOldDeviceTransferCode(transfer.transferChallengeId(), "123456", null))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.TRANSFER_CODE_NOT_READY);

        OtpChallengeService.CreatedOldDeviceTransferCode code =
                service.createOldDeviceTransferCode(userId, "dev-old");
        assertThat(code.rawCode()).matches("\\d{6}");
        assertThat(logAppender.list).noneMatch(e -> e.getFormattedMessage().contains("[OTP-SMS]"));

        String wrongCode = "000000".equals(code.rawCode()) ? "111111" : "000000";
        assertThatThrownBy(() -> service.verifyOldDeviceTransferCode(transfer.transferChallengeId(), wrongCode, null))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_TRANSFER_CODE);

        OtpChallengeService.DeviceTransferVerifyChallenge verified =
                service.verifyOldDeviceTransferCode(transfer.transferChallengeId(), code.rawCode(), null);
        assertThat(verified.deviceId()).isEqualTo("dev-new");
        assertThat(service.getPendingTransferNotice(userId)).isEmpty();
    }

    @Test
    void oldDeviceTransferCodeAbortsSessionOnMaxFailedAttemptsAndPinRateLimitLocksAfterFiveFailures() {
        UUID userId = UUID.randomUUID();
        UUID kcId = UUID.randomUUID();
        OtpChallengeService.CreatedDeviceTransferChallenge transfer = service.createDeviceTransferVerifyChallenge(
                userId, kcId, "0912345678", "dev-new", "Safari", "ref-secret", "Chrome"
        );
        OtpChallengeService.CreatedOldDeviceTransferCode code =
                service.createOldDeviceTransferCode(userId, "dev-old");
        String wrongCode = "000000".equals(code.rawCode()) ? "111111" : "000000";
        AtomicBoolean aborted = new AtomicBoolean(false);

        for (int i = 1; i <= 4; i++) {
            assertThatThrownBy(() -> service.verifyOldDeviceTransferCode(
                    transfer.transferChallengeId(), wrongCode, t -> aborted.set(true)))
                    .isInstanceOf(ApiException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.INVALID_TRANSFER_CODE);
            assertThat(aborted).isFalse();
        }

        assertThatThrownBy(() -> service.verifyOldDeviceTransferCode(
                transfer.transferChallengeId(), wrongCode, t -> aborted.set(true)))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.OTP_MAX_ATTEMPTS);
        assertThat(aborted).isTrue();
        assertThat(service.getPendingTransferNotice(userId)).isEmpty();

        for (int i = 0; i < 5; i++) {
            service.assertPinNotLocked(userId);
            service.recordPinFailure(userId);
        }
        assertThatThrownBy(() -> service.assertPinNotLocked(userId))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.PIN_RATE_LIMITED);

        service.clearPinFailures(userId);
        service.assertPinNotLocked(userId);
    }

    @Test
    void resendPasswordResetLoginRateLimitAndLocalizedRemainingAttemptsWork() {
        OtpChallengeService.CreatedChallenge reg = service.createRegisterChallenge(
                "0912345678", "Nguyen Van A", "StrongPass!1", "pin-hash",
                "dev-1", "Chrome", "0912345678", null
        );
        OtpChallengeService.CreatedChallenge regResent = service.resendRegisterChallenge(reg.challengeId());
        assertThat(regResent.challengeId()).isEqualTo(reg.challengeId());
        assertThat(service.verifyRegisterChallenge(reg.challengeId(), regResent.rawOtp()).fullName())
                .isEqualTo("Nguyen Van A");

        assertThatThrownBy(() -> service.resendRegisterChallenge("missing-reg"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getErrorCode()).isEqualTo(ErrorCode.CHALLENGE_EXPIRED);
                    assertThat(apiEx.getMessageKey()).isEqualTo("error.challenge.register_resend_expired");
                });

        UUID kcId = UUID.randomUUID();
        OtpChallengeService.CreatedChallenge fp = service.createPasswordResetChallenge(kcId, "0987654312");
        String wrongOtp = "000000".equals(fp.rawOtp()) ? "111111" : "000000";

        assertThatThrownBy(() -> service.verifyPasswordResetChallenge(fp.challengeId(), wrongOtp))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getErrorCode()).isEqualTo(ErrorCode.INVALID_OTP);
                    assertThat(MessageResolver.defaultResolver().resolve(apiEx))
                            .isEqualTo("Mã xác thực OTP chưa chính xác. Quý khách còn 4 lần thử.");
                    assertThat(MessageResolver.forLocale(Locale.ENGLISH).resolve(apiEx))
                            .isEqualTo("The OTP verification code is incorrect. You have 4 attempts remaining.");
                });

        OtpChallengeService.PasswordResetChallenge verifiedFp =
                service.verifyPasswordResetChallenge(fp.challengeId(), fp.rawOtp());
        assertThat(verifiedFp.keycloakId()).isEqualTo(kcId);

        assertThatThrownBy(() -> service.verifyPasswordResetChallenge(fp.challengeId(), fp.rawOtp()))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CHALLENGE_EXPIRED);

        for (int i = 0; i < 4; i++) {
            service.createPasswordResetChallenge(kcId, "0987654312");
        }
        assertThatThrownBy(() -> service.createPasswordResetChallenge(kcId, "0987654312"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getErrorCode()).isEqualTo(ErrorCode.OTP_RATE_LIMIT_EXCEEDED);
                    assertThat(MessageResolver.forLocale(Locale.ENGLISH).resolve(apiEx))
                            .contains("more than 5 times in 1 hour");
                });

        for (int i = 0; i < 10; i++) {
            service.assertLoginNotLocked("0912345678");
            service.recordLoginFailure("0912345678");
        }
        assertThatThrownBy(() -> service.assertLoginNotLocked("0912345678"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.LOGIN_RATE_LIMITED);
        service.clearLoginFailures("0912345678");
        service.assertLoginNotLocked("0912345678");
    }
}
