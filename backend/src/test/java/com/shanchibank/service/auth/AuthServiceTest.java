package com.shanchibank.service.auth;

import com.shanchibank.config.AppProperties;
import com.shanchibank.domain.entity.AccountEntity;
import com.shanchibank.domain.entity.DeviceEntity;
import com.shanchibank.domain.entity.UserEntity;
import com.shanchibank.domain.enums.AccountStatus;
import com.shanchibank.domain.enums.AccountType;
import com.shanchibank.domain.enums.UserStatus;
import com.shanchibank.dto.auth.*;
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
        props.getOtp().setRequireOnEveryLogin(true);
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
                props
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
    void loginOnTrustedDeviceRequiresOtpWhenRequireOnEveryLoginIsEnabled() {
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
        when(otpChallengeService.createDeviceVerifyChallenge(
                userId, kcId, "0912345678", "dev-trusted", "Chrome", "ref-jwt", "LOGIN"))
                .thenReturn(new OtpChallengeService.CreatedChallenge("login-chal-1", "445566", 300L));

        AuthResponse res = authService.login(new LoginRequest("0912345678", "StrongPass!1", "dev-trusted", "Chrome"));

        assertThat(res.status()).isEqualTo("LOGIN_OTP_REQUIRED");
        assertThat(res.accessToken()).isNull();
        assertThat(res.challenge()).isNotNull();
        assertThat(res.challenge().challengeId()).isEqualTo("login-chal-1");
        verify(otpChallengeService).clearLoginFailures("0912345678");
    }

    @Test
    void loginOnTrustedDeviceReturnsTokensImmediatelyWhenOtpNotRequiredOnEveryLogin() {
        props.getOtp().setRequireOnEveryLogin(false);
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
    }

    @Test
    void loginOnNewDeviceHoldsTokensAndRequiresDeviceBindingOtpVerification() {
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
    void verifyDeviceTrustsDeviceAndExchangesRefreshToken() {
        UUID kcId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserEntity user = UserEntity.builder()
                .id(userId).keycloakId(kcId).phoneNumber("0987654312")
                .fullName("Khách hàng").passwordHash("[KEYCLOAK_MANAGED]")
                .pinCodeHash("hash").status(UserStatus.ACTIVE).build();

        OtpChallengeService.DeviceVerifyChallenge chal = new OtpChallengeService.DeviceVerifyChallenge(
                userId, kcId, "0987654312", "new-phone", "iPhone", "otp-hash", "ref-old", 0
        );

        when(otpChallengeService.verifyDeviceChallenge(eq("chal-123"), eq("654321"), any())).thenReturn(chal);
        when(keycloakAuthClient.refreshToken("ref-old"))
                .thenReturn(new KeycloakTokenResponse("acc-new", "ref-new", 300L, 1800L, "Bearer", "openid", null));
        when(jwtDecoder.decode("acc-new")).thenReturn(mockJwt(kcId, "0987654312", List.of("CUSTOMER")));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(deviceRepository.findByUserIdAndDeviceId(userId, "new-phone")).thenReturn(Optional.empty());
        when(ekycProfileRepository.findByUserId(userId)).thenReturn(Optional.empty());
        when(accountRepository.findAllByUserIdOrderByCreatedAtAsc(userId)).thenReturn(List.of());
        when(deviceRepository.findAllByUserIdOrderByLastSignedInAtDesc(userId)).thenReturn(List.of());

        AuthResponse res = authService.verifyDevice(new VerifyDeviceRequest("chal-123", "654321"));

        assertThat(res.status()).isEqualTo("AUTHENTICATED");
        assertThat(res.accessToken()).isEqualTo("acc-new");
        verify(deviceRepository).save(argThat(d -> d.isTrusted() && "new-phone".equals(d.getDeviceId())));
    }

    private Jwt mockJwt(UUID subject, String username, List<String> roles) {
        return Jwt.withTokenValue("mock-token")
                .header("alg", "RS256")
                .subject(subject.toString())
                .claim("preferred_username", username)
                .claim("realm_access", Map.of("roles", roles))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
    }
}
