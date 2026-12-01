package com.shanchibank.service.auth;

import com.shanchibank.config.AppProperties;
import com.shanchibank.domain.entity.AccountEntity;
import com.shanchibank.domain.entity.DeviceEntity;
import com.shanchibank.domain.entity.UserEntity;
import com.shanchibank.domain.enums.AccountStatus;
import com.shanchibank.domain.enums.AccountType;
import com.shanchibank.domain.enums.UserStatus;
import com.shanchibank.dto.auth.*;
import com.shanchibank.exception.ApiException;
import com.shanchibank.exception.ErrorCode;
import com.shanchibank.i18n.MessageResolver;
import com.shanchibank.repository.AccountRepository;
import com.shanchibank.repository.DeviceRepository;
import com.shanchibank.repository.EkycProfileRepository;
import com.shanchibank.repository.UserRepository;
import com.shanchibank.service.keycloak.KeycloakAdminClient;
import com.shanchibank.service.keycloak.KeycloakAuthClient;
import com.shanchibank.service.keycloak.KeycloakTokenResponse;
import com.shanchibank.service.keycloak.KeycloakUserRepresentation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private EkycProfileRepository ekycProfileRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private DeviceRepository deviceRepository;
    @Mock private KeycloakAdminClient keycloakAdminClient;
    @Mock private KeycloakAuthClient keycloakAuthClient;
    @Mock private OtpChallengeService otpChallengeService;
    @Mock private JwtDecoder jwtDecoder;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private AppProperties props;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        PlatformTransactionManager txManager = new PlatformTransactionManager() {
            @Override
            public TransactionStatus getTransaction(org.springframework.transaction.TransactionDefinition definition) {
                return new SimpleTransactionStatus();
            }
            @Override public void commit(TransactionStatus status) {}
            @Override public void rollback(TransactionStatus status) {}
        };
        props = new AppProperties();
        props.getOtp().setExposeDevCode(false);
        props.getOtp().setWebotpDomain("localhost");

        authService = new AuthService(
                userRepository,
                ekycProfileRepository,
                accountRepository,
                deviceRepository,
                keycloakAdminClient,
                keycloakAuthClient,
                otpChallengeService,
                passwordEncoder,
                jwtDecoder,
                new TransactionTemplate(txManager),
                props,
                MessageResolver.defaultResolver()
        );
    }

    @Test
    void registerCreatesPendingOtpChallengeWithoutCreatingUserImmediately() {
        when(userRepository.existsByPhoneNumber("0912345678")).thenReturn(false);
        when(keycloakAdminClient.findUserByUsername("0912345678")).thenReturn(Optional.empty());
        when(accountRepository.existsByAccountNumber("0912345678")).thenReturn(false);
        when(otpChallengeService.createRegisterChallenge(
                eq("0912345678"), eq("Nguyen Van A"), eq("StrongPass!1"), anyString(),
                eq("web-dev-1"), eq("Chrome"), eq("0912345678"), isNull()))
                .thenReturn(new OtpChallengeService.CreatedChallenge("reg-chal-1", "112233", 300L));

        AuthResponse res = authService.register(new RegisterRequest(
                "+84912345678",
                "Nguyen Van A",
                "StrongPass!1",
                "123456",
                "web-dev-1",
                "Chrome",
                null,
                null
        ));

        assertThat(res.status()).isEqualTo("REGISTER_OTP_REQUIRED");
        assertThat(res.accessToken()).isNull();
        assertThat(res.challenge()).isNotNull();
        assertThat(res.challenge().challengeId()).isEqualTo("reg-chal-1");
        assertThat(res.challenge().devOtp()).isNull();
        assertThat(res.challenge().maskedPhone()).isEqualTo("091****678");
        verify(keycloakAdminClient, never()).createUser(anyString(), anyString(), anyString());
    }

    @Test
    void verifyRegistrationCreatesKeycloakUserPersistsEntitiesAndReturnsTokens() {
        UUID kcId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        OtpChallengeService.RegisterVerifyChallenge pending = new OtpChallengeService.RegisterVerifyChallenge(
                "0912345678", "Nguyen Van A", "StrongPass!1", "pin-hash",
                "web-dev-1", "Chrome", "0912345678", null, "otp-hash", 0
        );

        when(otpChallengeService.verifyRegisterChallenge("reg-chal-1", "112233")).thenReturn(pending);
        when(userRepository.existsByPhoneNumber("0912345678")).thenReturn(false);
        when(keycloakAdminClient.findUserByUsername("0912345678")).thenReturn(Optional.empty());
        when(accountRepository.existsByAccountNumber("0912345678")).thenReturn(false);
        when(keycloakAdminClient.createUser("0912345678", "StrongPass!1", "pin-hash")).thenReturn(kcId);
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> {
            UserEntity u = inv.getArgument(0);
            u.setId(userId);
            return u;
        });
        when(keycloakAuthClient.authenticateWithPassword("0912345678", "StrongPass!1"))
                .thenReturn(new KeycloakTokenResponse("acc-1", "ref-1", 300L, 1800L, "Bearer", "openid profile", null));
        when(jwtDecoder.decode("acc-1")).thenReturn(mockJwt(kcId, "0912345678", List.of("CUSTOMER")));
        when(ekycProfileRepository.findByUserId(userId)).thenReturn(Optional.empty());
        when(accountRepository.findAllByUserIdOrderByCreatedAtAsc(userId)).thenReturn(List.of(
                AccountEntity.builder().accountNumber("0912345678").accountType(AccountType.PAYMENT)
                        .balance(BigDecimal.ZERO).currency("VND").status(AccountStatus.ACTIVE).build()
        ));
        when(deviceRepository.findAllByUserIdOrderByLastSignedInAtDesc(userId)).thenReturn(List.of(
                DeviceEntity.builder().id(UUID.randomUUID()).deviceId("web-dev-1").deviceName("Chrome")
                        .trusted(true).lastSignedInAt(Instant.now()).build()
        ));

        AuthResponse res = authService.verifyRegistration(new VerifyDeviceRequest("reg-chal-1", "112233"));

        assertThat(res.status()).isEqualTo("REGISTERED");
        assertThat(res.accessToken()).isEqualTo("acc-1");
        assertThat(res.user().phoneNumber()).isEqualTo("0912345678");
        assertThat(res.user().roles()).containsExactly("CUSTOMER");
        verify(accountRepository).save(any(AccountEntity.class));
        verify(deviceRepository).save(any(DeviceEntity.class));
    }

    @Test
    void verifyRegistrationCompensatesByDeletingKeycloakUserWhenDatabaseFails() {
        UUID kcId = UUID.randomUUID();
        OtpChallengeService.RegisterVerifyChallenge pending = new OtpChallengeService.RegisterVerifyChallenge(
                "0912345678", "Nguyen Van A", "StrongPass!1", "pin-hash",
                "dev-1", "Chrome", "0912345678", null, "otp-hash", 0
        );

        when(otpChallengeService.verifyRegisterChallenge("reg-chal-1", "112233")).thenReturn(pending);
        when(userRepository.existsByPhoneNumber("0912345678")).thenReturn(false);
        when(keycloakAdminClient.findUserByUsername("0912345678")).thenReturn(Optional.empty());
        when(accountRepository.existsByAccountNumber("0912345678")).thenReturn(false);
        when(keycloakAdminClient.createUser("0912345678", "StrongPass!1", "pin-hash")).thenReturn(kcId);
        when(userRepository.save(any())).thenThrow(new RuntimeException("DB connection lost"));

        assertThatThrownBy(() -> authService.verifyRegistration(new VerifyDeviceRequest("reg-chal-1", "112233")))
                .isInstanceOf(RuntimeException.class);

        verify(keycloakAdminClient).deleteUserQuietly(kcId);
    }

    @Test
    void loginOnTrustedDeviceReturnsTokensDirectlyWithoutOtp() {
        UUID kcId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserEntity user = UserEntity.builder()
                .id(userId).keycloakId(kcId).phoneNumber("0912345678")
                .fullName("Nguyen Van A").passwordHash("[KEYCLOAK_MANAGED]")
                .pinCodeHash("hash").status(UserStatus.ACTIVE).build();
        DeviceEntity trustedDevice = DeviceEntity.builder()
                .id(UUID.randomUUID()).user(user).deviceId("dev-trusted")
                .deviceName("Chrome").trusted(true).lastSignedInAt(Instant.now()).build();

        when(userRepository.findByPhoneNumber("0912345678")).thenReturn(Optional.of(user));
        when(userRepository.findByKeycloakId(kcId)).thenReturn(Optional.of(user));
        when(keycloakAuthClient.authenticateWithPassword("0912345678", "StrongPass!1"))
                .thenReturn(new KeycloakTokenResponse("acc-jwt", "ref-jwt", 300L, 1800L, "Bearer", "openid profile", null));
        when(jwtDecoder.decode("acc-jwt")).thenReturn(mockJwt(kcId, "0912345678", List.of("CUSTOMER")));
        when(deviceRepository.findByUserIdAndDeviceId(userId, "dev-trusted")).thenReturn(Optional.of(trustedDevice));
        when(ekycProfileRepository.findByUserId(userId)).thenReturn(Optional.empty());
        when(accountRepository.findAllByUserIdOrderByCreatedAtAsc(userId)).thenReturn(List.of());
        when(deviceRepository.findAllByUserIdOrderByLastSignedInAtDesc(userId)).thenReturn(List.of(trustedDevice));

        AuthResponse res = authService.login(new LoginRequest("0912345678", "StrongPass!1", "dev-trusted", "Chrome"));

        assertThat(res.status()).isEqualTo("AUTHENTICATED");
        assertThat(res.accessToken()).isEqualTo("acc-jwt");
        assertThat(res.challenge()).isNull();
        assertThat(res.deviceSwitch()).isNull();
        verify(otpChallengeService).clearLoginFailures("0912345678");
        verify(otpChallengeService, never()).createDeviceVerifyChallenge(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void loginOnNewDeviceWhenTrustedDeviceExistsPromptsSwitchWithoutSendingOtp() {
        UUID kcId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserEntity user = UserEntity.builder()
                .id(userId).keycloakId(kcId).phoneNumber("0912345678")
                .fullName("Nguyen Van A").passwordHash("[KEYCLOAK_MANAGED]")
                .pinCodeHash("hash").status(UserStatus.ACTIVE).build();
        Instant oldSignedInAt = Instant.parse("2026-11-30T05:00:00Z");
        DeviceEntity oldTrustedDevice = DeviceEntity.builder()
                .id(UUID.randomUUID()).user(user).deviceId("dev-old")
                .deviceName("Chrome").trusted(true).lastSignedInAt(oldSignedInAt).build();

        when(userRepository.findByPhoneNumber("0912345678")).thenReturn(Optional.of(user));
        when(userRepository.findByKeycloakId(kcId)).thenReturn(Optional.of(user));
        when(keycloakAuthClient.authenticateWithPassword("0912345678", "StrongPass!1"))
                .thenReturn(new KeycloakTokenResponse("acc-jwt", "ref-temp", 300L, 1800L, "Bearer", "openid profile", null));
        when(jwtDecoder.decode("acc-jwt")).thenReturn(mockJwt(kcId, "0912345678", List.of("CUSTOMER")));
        when(deviceRepository.findByUserIdAndDeviceId(userId, "dev-new")).thenReturn(Optional.empty());
        when(deviceRepository.findAllByUserIdAndTrustedTrueOrderByLastSignedInAtDesc(userId))
                .thenReturn(List.of(oldTrustedDevice));
        when(otpChallengeService.createDeviceSwitchPending(
                userId, kcId, "0912345678", "dev-new", "Safari", "ref-temp",
                "dev-old", "Chrome", oldSignedInAt.toString()))
                .thenReturn(new OtpChallengeService.CreatedDeviceSwitchPending("confirm-1", 300L));

        AuthResponse res = authService.login(new LoginRequest("0912345678", "StrongPass!1", "dev-new", "Safari"));

        assertThat(res.status()).isEqualTo("DEVICE_SWITCH_CONFIRMATION_REQUIRED");
        assertThat(res.accessToken()).isNull();
        assertThat(res.challenge()).isNull();
        assertThat(res.deviceSwitch()).isNotNull();
        assertThat(res.deviceSwitch().confirmationId()).isEqualTo("confirm-1");
        assertThat(res.deviceSwitch().currentDevice().deviceName()).isEqualTo("Chrome");
        assertThat(res.deviceSwitch().newDevice().deviceName()).isEqualTo("Safari");
        verify(otpChallengeService, never()).createDeviceVerifyChallenge(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void loginOnRevokedOldDeviceWhenAnotherTrustedDeviceExistsPromptsSwitch() {
        UUID kcId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserEntity user = UserEntity.builder()
                .id(userId).keycloakId(kcId).phoneNumber("0912345678")
                .fullName("Nguyen Van A").passwordHash("[KEYCLOAK_MANAGED]")
                .pinCodeHash("hash").status(UserStatus.ACTIVE).build();
        DeviceEntity revokedDevice = DeviceEntity.builder()
                .id(UUID.randomUUID()).user(user).deviceId("dev-revoked")
                .deviceName("Old Chrome").trusted(false).lastSignedInAt(Instant.now()).build();
        DeviceEntity currentTrusted = DeviceEntity.builder()
                .id(UUID.randomUUID()).user(user).deviceId("dev-active")
                .deviceName("Safari").trusted(true).lastSignedInAt(Instant.now()).build();

        when(userRepository.findByPhoneNumber("0912345678")).thenReturn(Optional.of(user));
        when(userRepository.findByKeycloakId(kcId)).thenReturn(Optional.of(user));
        when(keycloakAuthClient.authenticateWithPassword("0912345678", "StrongPass!1"))
                .thenReturn(new KeycloakTokenResponse("acc-jwt", "ref-temp", 300L, 1800L, "Bearer", "openid", null));
        when(jwtDecoder.decode("acc-jwt")).thenReturn(mockJwt(kcId, "0912345678", List.of("CUSTOMER")));
        when(deviceRepository.findByUserIdAndDeviceId(userId, "dev-revoked")).thenReturn(Optional.of(revokedDevice));
        when(deviceRepository.findAllByUserIdAndTrustedTrueOrderByLastSignedInAtDesc(userId))
                .thenReturn(List.of(currentTrusted));
        when(otpChallengeService.createDeviceSwitchPending(
                eq(userId), eq(kcId), eq("0912345678"), eq("dev-revoked"), eq("Old Chrome"),
                eq("ref-temp"), eq("dev-active"), eq("Safari"), any()))
                .thenReturn(new OtpChallengeService.CreatedDeviceSwitchPending("confirm-2", 300L));

        AuthResponse res = authService.login(new LoginRequest("0912345678", "StrongPass!1", "dev-revoked", "Old Chrome"));

        assertThat(res.status()).isEqualTo("DEVICE_SWITCH_CONFIRMATION_REQUIRED");
        assertThat(res.deviceSwitch().currentDevice().deviceName()).isEqualTo("Safari");
    }

    @Test
    void loginOnNewDeviceWhenNoTrustedDeviceExistsRequiresOtpDirectly() {
        UUID kcId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(userRepository.findByPhoneNumber("0987654312")).thenReturn(Optional.empty());
        when(keycloakAuthClient.authenticateWithPassword("0987654312", "Pass123!"))
                .thenReturn(new KeycloakTokenResponse("acc-jwt", "ref-jwt", 300L, 1800L, "Bearer", "openid profile", null));
        when(jwtDecoder.decode("acc-jwt")).thenReturn(mockJwt(kcId, "0987654312", List.of("CUSTOMER")));
        when(userRepository.findByKeycloakId(kcId)).thenReturn(Optional.empty());
        when(keycloakAdminClient.findUserByUsername("0987654312")).thenReturn(Optional.of(
                new KeycloakUserRepresentation(kcId.toString(), "0987654312", true, Map.of("pin_code_hash", List.of("abhsdfr22")))
        ));
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> {
            UserEntity u = inv.getArgument(0);
            u.setId(userId);
            return u;
        });
        when(accountRepository.existsByAccountNumber("0987654312")).thenReturn(false);
        when(deviceRepository.findByUserIdAndDeviceId(userId, "new-phone")).thenReturn(Optional.empty());
        when(deviceRepository.findAllByUserIdAndTrustedTrueOrderByLastSignedInAtDesc(userId)).thenReturn(List.of());
        when(otpChallengeService.createDeviceVerifyChallenge(
                userId, kcId, "0987654312", "new-phone", "iPhone", "ref-jwt", "DEVICE_BINDING"))
                .thenReturn(new OtpChallengeService.CreatedChallenge("chal-123", "654321", 300L));

        AuthResponse res = authService.login(new LoginRequest("0987654312", "Pass123!", "new-phone", "iPhone"));

        assertThat(res.status()).isEqualTo("DEVICE_VERIFICATION_REQUIRED");
        assertThat(res.accessToken()).isNull();
        assertThat(res.refreshToken()).isNull();
        assertThat(res.challenge()).isNotNull();
        assertThat(res.challenge().challengeId()).isEqualTo("chal-123");
        assertThat(res.challenge().maskedPhone()).isEqualTo("098****312");
    }

    @Test
    void confirmDeviceSwitchConsumesPendingAndIssuesOtpAndCancelLogsOutTempSession() {
        UUID userId = UUID.randomUUID();
        UUID kcId = UUID.randomUUID();
        OtpChallengeService.DeviceSwitchPending pending = new OtpChallengeService.DeviceSwitchPending(
                userId, kcId, "0912345678", "dev-new", "Safari", "ref-temp",
                "dev-old", "Chrome", "2026-11-30T05:00:00Z"
        );

        when(otpChallengeService.consumeDeviceSwitchPending("confirm-1")).thenReturn(pending);
        when(otpChallengeService.createDeviceVerifyChallenge(
                userId, kcId, "0912345678", "dev-new", "Safari", "ref-temp", "DEVICE_SWITCH", true))
                .thenReturn(new OtpChallengeService.CreatedChallenge("chal-switch-1", "998877", 300L));

        AuthResponse confirmRes = authService.confirmDeviceSwitch(new DeviceSwitchConfirmationRequest("confirm-1"));
        assertThat(confirmRes.status()).isEqualTo("DEVICE_VERIFICATION_REQUIRED");
        assertThat(confirmRes.challenge().challengeId()).isEqualTo("chal-switch-1");

        when(otpChallengeService.popDeviceSwitchPendingQuietly("confirm-cancel")).thenReturn(Optional.of(pending));
        authService.cancelDeviceSwitch(new DeviceSwitchConfirmationRequest("confirm-cancel"));
        verify(keycloakAuthClient).logoutQuietly("ref-temp");
    }

    @Test
    void confirmDeviceSwitchLogsOutTempSessionWhenOtpRateLimitExceeded() {
        UUID userId = UUID.randomUUID();
        UUID kcId = UUID.randomUUID();
        OtpChallengeService.DeviceSwitchPending pending = new OtpChallengeService.DeviceSwitchPending(
                userId, kcId, "0912345678", "dev-new", "Safari", "ref-temp",
                "dev-old", "Chrome", null
        );

        when(otpChallengeService.consumeDeviceSwitchPending("confirm-rate")).thenReturn(pending);
        when(otpChallengeService.createDeviceVerifyChallenge(
                any(), any(), any(), any(), any(), any(), any(), eq(true)))
                .thenThrow(new ApiException(ErrorCode.OTP_RATE_LIMIT_EXCEEDED));

        assertThatThrownBy(() -> authService.confirmDeviceSwitch(new DeviceSwitchConfirmationRequest("confirm-rate")))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.OTP_RATE_LIMIT_EXCEEDED);
        verify(keycloakAuthClient).logoutQuietly("ref-temp");
    }

    @Test
    void verifyDeviceStep1RequiresOldDeviceTransferCodeBeforeTouchingDevices() {
        UUID kcId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserEntity user = UserEntity.builder()
                .id(userId).keycloakId(kcId).phoneNumber("0987654312")
                .fullName("Khách hàng").passwordHash("[KEYCLOAK_MANAGED]")
                .pinCodeHash("hash").status(UserStatus.ACTIVE).build();
        DeviceEntity oldTrusted = DeviceEntity.builder()
                .id(UUID.randomUUID()).user(user).deviceId("old-phone")
                .deviceName("Chrome").trusted(true).lastSignedInAt(Instant.now()).build();

        OtpChallengeService.DeviceVerifyChallenge chal = new OtpChallengeService.DeviceVerifyChallenge(
                userId, kcId, "0987654312", "new-phone", "iPhone", "otp-hash", "ref-old", true, 0
        );

        when(otpChallengeService.verifyDeviceChallenge(eq("chal-step1"), eq("654321"), any())).thenReturn(chal);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(deviceRepository.findAllByUserIdAndTrustedTrueOrderByLastSignedInAtDesc(userId))
                .thenReturn(List.of(oldTrusted));
        when(otpChallengeService.createDeviceTransferVerifyChallenge(
                userId, kcId, "0987654312", "new-phone", "iPhone", "ref-old", "Chrome"))
                .thenReturn(new OtpChallengeService.CreatedDeviceTransferChallenge("transfer-1", 300L, "Chrome", "iPhone"));

        AuthResponse res = authService.verifyDevice(new VerifyDeviceRequest("chal-step1", "654321"));

        assertThat(res.status()).isEqualTo("DEVICE_TRANSFER_CODE_REQUIRED");
        assertThat(res.accessToken()).isNull();
        assertThat(res.deviceTransfer()).isNotNull();
        assertThat(res.deviceTransfer().transferChallengeId()).isEqualTo("transfer-1");
        assertThat(res.deviceTransfer().currentDeviceName()).isEqualTo("Chrome");
        assertThat(res.deviceTransfer().newDeviceName()).isEqualTo("iPhone");
        assertThat(oldTrusted.isTrusted()).isTrue();
        verify(deviceRepository, never()).save(any());
        verify(deviceRepository, never()).saveAll(any());
        verify(keycloakAdminClient, never()).revokeOtherUserSessionsQuietly(any(), any());
    }

    @Test
    void verifyDeviceTransferCodeLinksNewDeviceUnlinksOldDevicesAndRevokesOldSessions() {
        UUID kcId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserEntity user = UserEntity.builder()
                .id(userId).keycloakId(kcId).phoneNumber("0987654312")
                .fullName("Khách hàng").passwordHash("[KEYCLOAK_MANAGED]")
                .pinCodeHash("hash").status(UserStatus.ACTIVE).build();
        DeviceEntity oldTrusted = DeviceEntity.builder()
                .id(UUID.randomUUID()).user(user).deviceId("old-phone")
                .deviceName("Chrome").trusted(true).lastSignedInAt(Instant.now()).build();

        OtpChallengeService.DeviceTransferVerifyChallenge pendingTransfer =
                new OtpChallengeService.DeviceTransferVerifyChallenge(
                        userId, kcId, "0987654312", "new-phone", "iPhone", "ref-old", "Chrome", 0
                );

        when(otpChallengeService.verifyOldDeviceTransferCode(eq("transfer-1"), eq("112233"), any()))
                .thenReturn(pendingTransfer);
        when(keycloakAuthClient.refreshToken("ref-old"))
                .thenReturn(new KeycloakTokenResponse("acc-new", "ref-new", 300L, 1800L, "Bearer", "openid", null));
        when(jwtDecoder.decode("acc-new")).thenReturn(mockJwt(kcId, "0987654312", List.of("CUSTOMER"), "sid-new"));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(deviceRepository.findAllByUserIdAndTrustedTrueOrderByLastSignedInAtDesc(userId))
                .thenReturn(List.of(oldTrusted));
        when(deviceRepository.findByUserIdAndDeviceId(userId, "new-phone")).thenReturn(Optional.empty());
        when(keycloakAdminClient.revokeOtherUserSessionsQuietly(kcId, "sid-new")).thenReturn(List.of("sid-old"));
        when(ekycProfileRepository.findByUserId(userId)).thenReturn(Optional.empty());
        when(accountRepository.findAllByUserIdOrderByCreatedAtAsc(userId)).thenReturn(List.of());
        when(deviceRepository.findAllByUserIdOrderByLastSignedInAtDesc(userId)).thenReturn(List.of());

        AuthResponse res = authService.verifyDeviceTransferCode(new VerifyDeviceTransferRequest("transfer-1", "112233"));

        assertThat(res.status()).isEqualTo("AUTHENTICATED");
        assertThat(res.accessToken()).isEqualTo("acc-new");
        assertThat(oldTrusted.isTrusted()).isFalse();
        verify(deviceRepository).saveAll(argThat(list -> {
            List<DeviceEntity> items = (List<DeviceEntity>) list;
            return items.size() == 1 && !items.getFirst().isTrusted() && "old-phone".equals(items.getFirst().getDeviceId());
        }));
        verify(deviceRepository).flush();
        verify(deviceRepository).save(argThat(d -> d.isTrusted() && "new-phone".equals(d.getDeviceId())));
        verify(keycloakAdminClient).revokeOtherUserSessionsQuietly(kcId, "sid-new");
        verify(otpChallengeService).markSessionsRevoked(List.of("sid-old"), 900L);
    }

    @Test
    void generateTransferCodeOnTrustedDeviceValidatesTrustedDeviceAndPin() {
        UUID kcId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserEntity user = UserEntity.builder()
                .id(userId).keycloakId(kcId).phoneNumber("0912345678")
                .fullName("Nguyen Van A").passwordHash("[KEYCLOAK_MANAGED]")
                .pinCodeHash(passwordEncoder.encode("123456")).status(UserStatus.ACTIVE).build();
        DeviceEntity trustedOld = DeviceEntity.builder()
                .id(UUID.randomUUID()).user(user).deviceId("dev-old")
                .deviceName("Chrome").trusted(true).lastSignedInAt(Instant.now()).build();
        Jwt jwt = mockJwt(kcId, "0912345678", List.of("CUSTOMER"), "sid-old");

        when(userRepository.findByKeycloakId(kcId)).thenReturn(Optional.of(user));
        assertThatThrownBy(() -> authService.generateTransferCodeOnTrustedDevice(
                jwt, null, new GenerateTransferCodeRequest("123456")))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.DEVICE_NOT_TRUSTED);

        when(deviceRepository.findByUserIdAndDeviceId(userId, "dev-old")).thenReturn(Optional.of(trustedOld));
        assertThatThrownBy(() -> authService.generateTransferCodeOnTrustedDevice(
                jwt, "dev-old", new GenerateTransferCodeRequest("999999")))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_PIN_CODE);
        verify(otpChallengeService).recordPinFailure(userId);

        Instant expiresAt = Instant.parse("2026-11-30T10:00:00Z");
        when(otpChallengeService.createOldDeviceTransferCode(userId, "dev-old"))
                .thenReturn(new OtpChallengeService.CreatedOldDeviceTransferCode("654321", 300L, expiresAt));

        DeviceTransferCodeDto codeDto = authService.generateTransferCodeOnTrustedDevice(
                jwt, "dev-old", new GenerateTransferCodeRequest("123456"));
        assertThat(codeDto.code()).isEqualTo("654321");
        assertThat(codeDto.expiresInSeconds()).isEqualTo(300L);
        verify(otpChallengeService).clearPinFailures(userId);
    }

    @Test
    void cancelDeviceTransferLogsOutTemporaryKeycloakSession() {
        OtpChallengeService.DeviceTransferVerifyChallenge pending =
                new OtpChallengeService.DeviceTransferVerifyChallenge(
                        UUID.randomUUID(), UUID.randomUUID(), "0912345678",
                        "dev-new", "Safari", "ref-temp", "Chrome", 0
                );
        when(otpChallengeService.cancelDeviceTransferVerifyQuietly("transfer-cancel"))
                .thenReturn(Optional.of(pending));

        authService.cancelDeviceTransfer(new CancelDeviceTransferRequest("transfer-cancel"));

        verify(keycloakAuthClient).logoutQuietly("ref-temp");
    }

    @Test
    void verifyDeviceInitialBindingWithoutOldDeviceStillCompletesDirectly() {
        UUID kcId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserEntity user = UserEntity.builder()
                .id(userId).keycloakId(kcId).phoneNumber("0987654312")
                .fullName("Khách hàng").passwordHash("[KEYCLOAK_MANAGED]")
                .pinCodeHash("hash").status(UserStatus.ACTIVE).build();

        OtpChallengeService.DeviceVerifyChallenge chal = new OtpChallengeService.DeviceVerifyChallenge(
                userId, kcId, "0987654312", "new-phone", "iPhone", "otp-hash", "ref-old", false, 0
        );

        when(otpChallengeService.verifyDeviceChallenge(eq("chal-123"), eq("654321"), any())).thenReturn(chal);
        when(keycloakAuthClient.refreshToken("ref-old"))
                .thenReturn(new KeycloakTokenResponse("acc-new", "ref-new", 300L, 1800L, "Bearer", "openid", null));
        when(jwtDecoder.decode("acc-new")).thenReturn(mockJwt(kcId, "0987654312", List.of("CUSTOMER"), "sid-new"));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(deviceRepository.findAllByUserIdAndTrustedTrueOrderByLastSignedInAtDesc(userId)).thenReturn(List.of());
        when(deviceRepository.findByUserIdAndDeviceId(userId, "new-phone")).thenReturn(Optional.empty());
        when(keycloakAdminClient.revokeOtherUserSessionsQuietly(kcId, "sid-new")).thenReturn(List.of());
        when(ekycProfileRepository.findByUserId(userId)).thenReturn(Optional.empty());
        when(accountRepository.findAllByUserIdOrderByCreatedAtAsc(userId)).thenReturn(List.of());
        when(deviceRepository.findAllByUserIdOrderByLastSignedInAtDesc(userId)).thenReturn(List.of());

        AuthResponse res = authService.verifyDevice(new VerifyDeviceRequest("chal-123", "654321"));

        assertThat(res.status()).isEqualTo("AUTHENTICATED");
        assertThat(res.accessToken()).isEqualTo("acc-new");
        verify(deviceRepository).save(argThat(d -> d.isTrusted() && "new-phone".equals(d.getDeviceId())));
    }

    @Test
    void refreshAndGetMeRejectUntrustedDeviceAndRevokedSession() {
        UUID kcId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserEntity user = UserEntity.builder()
                .id(userId).keycloakId(kcId).phoneNumber("0912345678")
                .fullName("Nguyen Van A").passwordHash("[KEYCLOAK_MANAGED]")
                .pinCodeHash("hash").status(UserStatus.ACTIVE).build();
        DeviceEntity untrustedOld = DeviceEntity.builder()
                .id(UUID.randomUUID()).user(user).deviceId("dev-old")
                .deviceName("Chrome").trusted(false).lastSignedInAt(Instant.now()).build();

        assertThatThrownBy(() -> authService.refresh(new RefreshTokenRequest("ref-old"), null))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.DEVICE_NOT_TRUSTED);
        verify(keycloakAuthClient).logoutQuietly("ref-old");

        when(keycloakAuthClient.refreshToken("ref-unlinked"))
                .thenReturn(new KeycloakTokenResponse("acc-1", "ref-1", 300L, 1800L, "Bearer", "openid", null));
        when(jwtDecoder.decode("acc-1")).thenReturn(mockJwt(kcId, "0912345678", List.of("CUSTOMER"), "sid-active"));
        when(userRepository.findByKeycloakId(kcId)).thenReturn(Optional.of(user));
        when(deviceRepository.findByUserIdAndDeviceId(userId, "dev-old")).thenReturn(Optional.of(untrustedOld));

        assertThatThrownBy(() -> authService.refresh(new RefreshTokenRequest("ref-unlinked"), "dev-old"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.DEVICE_NOT_TRUSTED);
        verify(keycloakAuthClient).logoutQuietly("ref-1");

        Jwt revokedJwt = mockJwt(kcId, "0912345678", List.of("CUSTOMER"), "sid-revoked");
        when(otpChallengeService.isSessionRevoked("sid-revoked")).thenReturn(true);
        assertThatThrownBy(() -> authService.getMe(revokedJwt, "dev-new"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.DEVICE_NOT_TRUSTED);

        Jwt validJwt = mockJwt(kcId, "0912345678", List.of("CUSTOMER"), "sid-other");
        assertThatThrownBy(() -> authService.getMe(validJwt, "dev-old"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.DEVICE_NOT_TRUSTED);
    }

    @Test
    void unnamedDevicesFallbackToUnknownNameAndRevokeSupportsRecordUuid() {
        UUID kcId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID oldRecordId = UUID.randomUUID();
        UserEntity user = UserEntity.builder()
                .id(userId).keycloakId(kcId).phoneNumber("0912345678")
                .fullName("Nguyen Van A").passwordHash("[KEYCLOAK_MANAGED]")
                .pinCodeHash("hash").status(UserStatus.ACTIVE).build();
        DeviceEntity unnamedTrusted = DeviceEntity.builder()
                .id(oldRecordId).user(user).deviceId("dev-old")
                .deviceName(null).trusted(true).lastSignedInAt(Instant.now()).build();

        when(userRepository.findByPhoneNumber("0912345678")).thenReturn(Optional.of(user));
        when(userRepository.findByKeycloakId(kcId)).thenReturn(Optional.of(user));
        when(keycloakAuthClient.authenticateWithPassword("0912345678", "StrongPass!1"))
                .thenReturn(new KeycloakTokenResponse("acc-jwt", "ref-temp", 300L, 1800L, "Bearer", "openid", null));
        when(jwtDecoder.decode("acc-jwt")).thenReturn(mockJwt(kcId, "0912345678", List.of("CUSTOMER")));
        when(deviceRepository.findByUserIdAndDeviceId(userId, "dev-new")).thenReturn(Optional.empty());
        when(deviceRepository.findAllByUserIdAndTrustedTrueOrderByLastSignedInAtDesc(userId))
                .thenReturn(List.of(unnamedTrusted));
        when(otpChallengeService.createDeviceSwitchPending(
                eq(userId), eq(kcId), eq("0912345678"), eq("dev-new"), isNull(),
                eq("ref-temp"), eq("dev-old"), isNull(), any()))
                .thenReturn(new OtpChallengeService.CreatedDeviceSwitchPending("confirm-unnamed", 300L));

        AuthResponse switchRes = authService.login(new LoginRequest("0912345678", "StrongPass!1", "dev-new", "   "));
        assertThat(switchRes.deviceSwitch().currentDevice().deviceName()).isEqualTo("Không xác định");
        assertThat(switchRes.deviceSwitch().newDevice().deviceName()).isEqualTo("Không xác định");

        Jwt jwt = mockJwt(kcId, "0912345678", List.of("CUSTOMER"), "sid-active");
        when(deviceRepository.findByUserIdAndDeviceId(userId, "dev-old")).thenReturn(Optional.of(unnamedTrusted));
        when(deviceRepository.findAllByUserIdOrderByLastSignedInAtDesc(userId)).thenReturn(List.of(unnamedTrusted));

        List<DeviceDto> listed = authService.listDevices(jwt, "dev-old");
        assertThat(listed).hasSize(1);
        assertThat(listed.getFirst().id()).isEqualTo(oldRecordId);
        assertThat(listed.getFirst().deviceName()).isEqualTo("Không xác định");

        when(deviceRepository.findByIdAndUserId(oldRecordId, userId)).thenReturn(Optional.of(unnamedTrusted));
        authService.revokeDevice(jwt, "dev-old", oldRecordId.toString());
        assertThat(unnamedTrusted.isTrusted()).isFalse();
        verify(deviceRepository).save(unnamedTrusted);
    }

    @Test
    void getMeFiltersInternalIdentityProviderRolesFromUserSummary() {
        UUID kcId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserEntity user = UserEntity.builder()
                .id(userId).keycloakId(kcId).phoneNumber("0912345678")
                .fullName("Nguyen Van A").passwordHash("[KEYCLOAK_MANAGED]")
                .pinCodeHash("hash").status(UserStatus.ACTIVE).build();
        DeviceEntity trustedDevice = DeviceEntity.builder()
                .id(UUID.randomUUID()).user(user).deviceId("dev-1")
                .deviceName("Chrome").trusted(true).lastSignedInAt(Instant.now()).build();

        when(userRepository.findByKeycloakId(kcId)).thenReturn(Optional.of(user));
        when(deviceRepository.findByUserIdAndDeviceId(userId, "dev-1")).thenReturn(Optional.of(trustedDevice));
        when(accountRepository.findAllByUserIdOrderByCreatedAtAsc(userId)).thenReturn(List.of());
        when(deviceRepository.findAllByUserIdOrderByLastSignedInAtDesc(userId)).thenReturn(List.of(trustedDevice));

        Jwt jwt = mockJwt(
                kcId,
                "0912345678",
                List.of("default-roles-shanchi_realm", "offline_access", "uma_authorization", "CUSTOMER", " ")
        );

        AuthResponse res = authService.getMe(jwt, "dev-1");
        assertThat(res.user().roles()).containsExactly("CUSTOMER");
    }

    @Test
    void registerSupportsCustomTenDigitAccountAndRejectsDuplicates() {
        when(userRepository.existsByPhoneNumber("0912345678")).thenReturn(false);
        when(keycloakAdminClient.findUserByUsername("0912345678")).thenReturn(Optional.empty());
        when(accountRepository.existsByAccountNumber("8888666699")).thenReturn(false);
        when(otpChallengeService.createRegisterChallenge(
                eq("0912345678"), eq("Nguyen Van A"), eq("StrongPass!1"), anyString(),
                eq("web-dev-1"), eq("Chrome"), eq("8888666699"), isNull()))
                .thenReturn(new OtpChallengeService.CreatedChallenge("reg-custom", "112233", 300L));

        AuthResponse res = authService.register(new RegisterRequest(
                "0912345678", "Nguyen Van A", "StrongPass!1", "123456",
                "web-dev-1", "Chrome", " 8888666699 ", null
        ));
        assertThat(res.status()).isEqualTo("REGISTER_OTP_REQUIRED");
        assertThat(res.message()).contains("OTP");

        when(userRepository.existsByPhoneNumber("0912345678")).thenReturn(true);
        assertThatThrownBy(() -> authService.register(new RegisterRequest(
                "0912345678", "Nguyen Van A", "StrongPass!1", "123456",
                "web-dev-1", "Chrome", null, null)))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.PHONE_ALREADY_REGISTERED);

        when(userRepository.existsByPhoneNumber("0912345678")).thenReturn(false);
        when(accountRepository.existsByAccountNumber("8888666699")).thenReturn(true);
        assertThatThrownBy(() -> authService.register(new RegisterRequest(
                "0912345678", "Nguyen Van A", "StrongPass!1", "123456",
                "web-dev-1", "Chrome", "8888666699", null)))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ACCOUNT_NUMBER_TAKEN);
    }

    @Test
    void forgotResetResendLogoutBlockedAndEnglishResolutionWork() {
        when(keycloakAdminClient.findUserByUsername("0912345678")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.forgotPassword(new ForgotPasswordRequest("0912345678")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getErrorCode()).isEqualTo(ErrorCode.USER_NOT_FOUND);
                    assertThat(apiEx.getMessageKey()).isEqualTo("error.auth.phone_not_registered");
                    assertThat(MessageResolver.forLocale(Locale.ENGLISH).resolve(apiEx))
                            .isEqualTo("This phone number is not registered with Shanchi Bank.");
                });

        UUID kcId = UUID.randomUUID();
        when(keycloakAdminClient.findUserByUsername("0912345678"))
                .thenReturn(Optional.of(new KeycloakUserRepresentation(kcId.toString(), "0912345678", true, Map.of())));
        when(otpChallengeService.createPasswordResetChallenge(kcId, "0912345678"))
                .thenReturn(new OtpChallengeService.CreatedChallenge("chal-fp", "654321", 300L));

        ChallengeDto fpDto = authService.forgotPassword(new ForgotPasswordRequest("0912345678"));
        assertThat(fpDto.challengeId()).isEqualTo("chal-fp");
        assertThat(fpDto.maskedPhone()).isEqualTo("091****678");

        when(otpChallengeService.verifyPasswordResetChallenge("chal-fp", "654321"))
                .thenReturn(new OtpChallengeService.PasswordResetChallenge(kcId, "0912345678", "hash", 0));
        authService.resetPassword(new ResetPasswordRequest("chal-fp", "654321", "NewPass!1"));
        verify(keycloakAdminClient).resetPassword(kcId, "NewPass!1");
        verify(otpChallengeService).clearLoginFailures("0912345678");

        when(otpChallengeService.resendRegisterChallenge("chal-reg"))
                .thenReturn(new OtpChallengeService.CreatedChallenge("chal-reg", "111222", 300L));
        assertThat(authService.resendRegistrationOtp(new ResendChallengeRequest("chal-reg")).challengeId())
                .isEqualTo("chal-reg");

        when(otpChallengeService.resendDeviceChallenge("chal-dev"))
                .thenReturn(new OtpChallengeService.CreatedChallenge("chal-dev", "333444", 300L));
        assertThat(authService.resendDeviceOtp(new ResendChallengeRequest("chal-dev")).challengeId())
                .isEqualTo("chal-dev");

        authService.logout(new LogoutRequest("ref-logout"));
        verify(keycloakAuthClient).logoutQuietly("ref-logout");

        UserEntity blocked = UserEntity.builder()
                .id(UUID.randomUUID()).keycloakId(kcId).phoneNumber("0912345678")
                .fullName("Blocked").passwordHash("[KEYCLOAK_MANAGED]")
                .pinCodeHash("hash").status(UserStatus.BLOCKED).build();
        when(userRepository.findByPhoneNumber("0912345678")).thenReturn(Optional.of(blocked));
        assertThatThrownBy(() -> authService.login(new LoginRequest("0912345678", "StrongPass!1", "dev-1", "Chrome")))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ACCOUNT_BLOCKED);

        PlatformTransactionManager txManager = new PlatformTransactionManager() {
            @Override
            public TransactionStatus getTransaction(org.springframework.transaction.TransactionDefinition definition) {
                return new SimpleTransactionStatus();
            }
            @Override public void commit(TransactionStatus status) {}
            @Override public void rollback(TransactionStatus status) {}
        };
        AuthService enAuthService = new AuthService(
                userRepository, ekycProfileRepository, accountRepository, deviceRepository,
                keycloakAdminClient, keycloakAuthClient, otpChallengeService, passwordEncoder,
                jwtDecoder, new TransactionTemplate(txManager), props, MessageResolver.forLocale(Locale.ENGLISH)
        );
        UUID userId = UUID.randomUUID();
        UserEntity active = UserEntity.builder()
                .id(userId).keycloakId(kcId).phoneNumber("0912345678")
                .fullName("Nguyen Van A").passwordHash("[KEYCLOAK_MANAGED]")
                .pinCodeHash("hash").status(UserStatus.ACTIVE).build();
        DeviceEntity unnamed = DeviceEntity.builder()
                .id(UUID.randomUUID()).user(active).deviceId("dev-en")
                .deviceName(null).trusted(true).lastSignedInAt(Instant.now()).build();
        when(userRepository.findByKeycloakId(kcId)).thenReturn(Optional.of(active));
        when(deviceRepository.findByUserIdAndDeviceId(userId, "dev-en")).thenReturn(Optional.of(unnamed));
        when(deviceRepository.findAllByUserIdOrderByLastSignedInAtDesc(userId)).thenReturn(List.of(unnamed));
        when(accountRepository.findAllByUserIdOrderByCreatedAtAsc(userId)).thenReturn(List.of());
        when(ekycProfileRepository.findByUserId(userId)).thenReturn(Optional.empty());
        when(otpChallengeService.isSessionRevoked("sid-en")).thenReturn(false);

        AuthResponse enMe = enAuthService.getMe(mockJwt(kcId, "0912345678", List.of("CUSTOMER"), "sid-en"), "dev-en");
        assertThat(enMe.devices()).hasSize(1);
        assertThat(enMe.devices().getFirst().deviceName()).isEqualTo("Unknown device");

        when(otpChallengeService.isSessionRevoked("sid-revoked")).thenReturn(true);
        assertThatThrownBy(() -> enAuthService.getMe(mockJwt(kcId, "0912345678", List.of("CUSTOMER"), "sid-revoked"), "dev-en"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getErrorCode()).isEqualTo(ErrorCode.DEVICE_NOT_TRUSTED);
                    assertThat(apiEx.getMessageKey()).isEqualTo("error.device.session_transferred");
                });
    }

    private Jwt mockJwt(UUID subject, String username, List<String> roles) {
        return mockJwt(subject, username, roles, "sid-" + subject);
    }

    private Jwt mockJwt(UUID subject, String username, List<String> roles, String sid) {
        return Jwt.withTokenValue("mock-token")
                .header("alg", "RS256")
                .subject(subject.toString())
                .claim("preferred_username", username)
                .claim("realm_access", Map.of("roles", roles))
                .claim("sid", sid)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
    }
}
