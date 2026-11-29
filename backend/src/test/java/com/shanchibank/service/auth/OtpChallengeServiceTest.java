package com.shanchibank.service.auth;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shanchibank.config.AppProperties;
import com.shanchibank.exception.ApiException;
import com.shanchibank.exception.ErrorCode;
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
import java.util.Map;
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
}
