package com.shanchibank.service.auth;

import com.shanchibank.config.AppProperties;
import com.shanchibank.domain.entity.AccountEntity;
import com.shanchibank.domain.entity.DeviceEntity;
import com.shanchibank.domain.entity.EkycProfileEntity;
import com.shanchibank.domain.entity.UserEntity;
import com.shanchibank.domain.enums.AccountStatus;
import com.shanchibank.domain.enums.AccountType;
import com.shanchibank.domain.enums.UserStatus;
import com.shanchibank.dto.auth.*;
import com.shanchibank.exception.ApiException;
import com.shanchibank.exception.ErrorCode;
import com.shanchibank.repository.AccountRepository;
import com.shanchibank.repository.DeviceRepository;
import com.shanchibank.repository.EkycProfileRepository;
import com.shanchibank.repository.UserRepository;
import com.shanchibank.service.keycloak.KeycloakAdminClient;
import com.shanchibank.service.keycloak.KeycloakAuthClient;
import com.shanchibank.service.keycloak.KeycloakTokenResponse;
import com.shanchibank.service.keycloak.KeycloakUserRepresentation;
import com.shanchibank.validation.PhoneNumberValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String KEYCLOAK_MANAGED_PLACEHOLDER = "[KEYCLOAK_MANAGED]";

    private final UserRepository userRepository;
    private final EkycProfileRepository ekycProfileRepository;
    private final AccountRepository accountRepository;
    private final DeviceRepository deviceRepository;
    private final KeycloakAdminClient keycloakAdminClient;
    private final KeycloakAuthClient keycloakAuthClient;
    private final OtpChallengeService otpChallengeService;
    private final PasswordEncoder passwordEncoder;
    private final JwtDecoder jwtDecoder;
    private final TransactionTemplate transactionTemplate;
    private final AppProperties appProperties;

    public AuthResponse register(RegisterRequest req) {
        String phone = req.phoneNumber();
        String fullName = req.fullName().trim();
        String deviceId = req.deviceId().trim();
        String deviceName = normalizeDeviceName(req.deviceName());
        String accountNumber = (req.accountNumber() != null && !req.accountNumber().isBlank())
                ? req.accountNumber().trim().toUpperCase(Locale.ROOT)
                : phone;

        validateRegistrationAvailability(phone, accountNumber);

        String pinCodeHash = passwordEncoder.encode(req.pinCode());
        OtpChallengeService.CreatedChallenge challenge = otpChallengeService.createRegisterChallenge(
                phone,
                fullName,
                req.password(),
                pinCodeHash,
                deviceId,
                deviceName,
                accountNumber,
                req.publicKey()
        );

        return challengeResponse(
                "REGISTER_OTP_REQUIRED",
                "Vui lòng nhập mã OTP 6 chữ số để xác thực số điện thoại và hoàn tất đăng ký.",
                challenge,
                phone
        );
    }

    public AuthResponse verifyRegistration(VerifyDeviceRequest req) {
        OtpChallengeService.RegisterVerifyChallenge pending = otpChallengeService.verifyRegisterChallenge(
                req.challengeId().trim(),
                req.otp().trim()
        );

        validateRegistrationAvailability(pending.phoneNumber(), pending.accountNumber());

        UUID keycloakUserId = keycloakAdminClient.createUser(
                pending.phoneNumber(),
                pending.rawPassword(),
                pending.pinCodeHash()
        );

        UserEntity savedUser;
        try {
            savedUser = transactionTemplate.execute(status -> {
                UserEntity user = UserEntity.builder()
                        .keycloakId(keycloakUserId)
                        .phoneNumber(pending.phoneNumber())
                        .fullName(pending.fullName())
                        .passwordHash(KEYCLOAK_MANAGED_PLACEHOLDER)
                        .pinCodeHash(pending.pinCodeHash())
                        .status(UserStatus.ACTIVE)
                        .build();
                UserEntity persisted = userRepository.save(user);

                AccountEntity account = AccountEntity.builder()
                        .accountNumber(pending.accountNumber())
                        .user(persisted)
                        .accountType(AccountType.PAYMENT)
                        .balance(BigDecimal.ZERO)
                        .currency("VND")
                        .status(AccountStatus.ACTIVE)
                        .build();
                accountRepository.save(account);

                DeviceEntity device = DeviceEntity.builder()
                        .user(persisted)
                        .deviceId(pending.deviceId())
                        .deviceName(pending.deviceName())
                        .trusted(true)
                        .publicKey(pending.publicKey())
                        .lastSignedInAt(Instant.now())
                        .build();
                deviceRepository.save(device);
                return persisted;
            });
        } catch (RuntimeException ex) {
            keycloakAdminClient.deleteUserQuietly(keycloakUserId);
            throw ex;
        }

        KeycloakTokenResponse tokens = keycloakAuthClient.authenticateWithPassword(
                pending.phoneNumber(),
                pending.rawPassword()
        );
        List<String> roles = extractRoles(jwtDecoder.decode(tokens.accessToken()));

        return authenticatedResponse(
                "REGISTERED",
                "Xác thực số điện thoại và tạo tài khoản Shanchi Bank thành công",
                tokens,
                savedUser,
                roles,
                pending.deviceId()
        );
    }

    public ChallengeDto resendRegistrationOtp(ResendChallengeRequest req) {
        OtpChallengeService.CreatedChallenge challenge = otpChallengeService.resendRegisterChallenge(req.challengeId().trim());
        return new ChallengeDto(
                challenge.challengeId(),
                null,
                challenge.expiresInSeconds(),
                appProperties.getOtp().getWebotpDomain(),
                appProperties.getOtp().isExposeDevCode() ? challenge.rawOtp() : null
        );
    }

    private void validateRegistrationAvailability(String phone, String accountNumber) {
        if (userRepository.existsByPhoneNumber(phone) || keycloakAdminClient.findUserByUsername(phone).isPresent()) {
            throw new ApiException(ErrorCode.PHONE_ALREADY_REGISTERED);
        }
        if (accountRepository.existsByAccountNumber(accountNumber)) {
            throw new ApiException(ErrorCode.ACCOUNT_NUMBER_TAKEN);
        }
    }

    public AuthResponse login(LoginRequest req) {
        String phone = req.phoneNumber();
        String deviceId = req.deviceId().trim();
        String deviceName = normalizeDeviceName(req.deviceName());

        otpChallengeService.assertLoginNotLocked(phone);

        userRepository.findByPhoneNumber(phone).ifPresent(existing -> {
            if (existing.getStatus() == UserStatus.BLOCKED) {
                throw new ApiException(ErrorCode.ACCOUNT_BLOCKED);
            }
        });

        KeycloakTokenResponse tokens;
        try {
            tokens = keycloakAuthClient.authenticateWithPassword(phone, req.password());
        } catch (ApiException ex) {
            if (ex.getErrorCode() == ErrorCode.INVALID_CREDENTIALS) {
                otpChallengeService.recordLoginFailure(phone);
            }
            throw ex;
        }

        otpChallengeService.clearLoginFailures(phone);

        Jwt jwt = jwtDecoder.decode(tokens.accessToken());
        UUID keycloakId = UUID.fromString(jwt.getSubject());
        List<String> roles = extractRoles(jwt);

        UserEntity user = findOrProvisionLocalUser(keycloakId, phone);
        if (user.getStatus() == UserStatus.BLOCKED) {
            keycloakAuthClient.logoutQuietly(tokens.refreshToken());
            throw new ApiException(ErrorCode.ACCOUNT_BLOCKED);
        }

        Optional<DeviceEntity> existingDevice = deviceRepository.findByUserIdAndDeviceId(user.getId(), deviceId);
        boolean isTrustedDevice = existingDevice.isPresent() && existingDevice.get().isTrusted();

        if (!appProperties.getOtp().isRequireOnEveryLogin() && isTrustedDevice) {
            transactionTemplate.executeWithoutResult(status -> {
                DeviceEntity device = existingDevice.get();
                device.setLastSignedInAt(Instant.now());
                if (deviceName != null) {
                    device.setDeviceName(deviceName);
                }
                deviceRepository.save(device);
            });
            return authenticatedResponse(
                    "AUTHENTICATED",
                    "Đăng nhập thành công",
                    tokens,
                    user,
                    roles,
                    deviceId
            );
        }

        String purpose = isTrustedDevice ? "LOGIN" : "DEVICE_BINDING";
        OtpChallengeService.CreatedChallenge challenge = otpChallengeService.createDeviceVerifyChallenge(
                user.getId(),
                keycloakId,
                phone,
                deviceId,
                deviceName,
                tokens.refreshToken(),
                purpose
        );

        String responseStatus = isTrustedDevice ? "LOGIN_OTP_REQUIRED" : "DEVICE_VERIFICATION_REQUIRED";
        String message = isTrustedDevice
                ? "Vui lòng nhập mã OTP 6 chữ số để xác thực số điện thoại khi đăng nhập."
                : "Phát hiện đăng nhập trên thiết bị mới. Vui lòng nhập mã OTP để xác thực thiết bị.";

        return challengeResponse(responseStatus, message, challenge, phone);
    }

    public AuthResponse verifyDevice(VerifyDeviceRequest req) {
        OtpChallengeService.DeviceVerifyChallenge challenge = otpChallengeService.verifyDeviceChallenge(
                req.challengeId().trim(),
                req.otp().trim(),
                keycloakAuthClient::logoutQuietly
        );

        KeycloakTokenResponse tokens = keycloakAuthClient.refreshToken(challenge.refreshToken());
        Jwt jwt = jwtDecoder.decode(tokens.accessToken());
        List<String> roles = extractRoles(jwt);

        UserEntity user = transactionTemplate.execute(status -> {
            UserEntity found = userRepository.findById(challenge.userId())
                    .orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND, "Không tìm thấy người dùng"));

            DeviceEntity device = deviceRepository.findByUserIdAndDeviceId(found.getId(), challenge.deviceId())
                    .orElseGet(() -> DeviceEntity.builder()
                            .user(found)
                            .deviceId(challenge.deviceId())
                            .build());
            device.setTrusted(true);
            if (challenge.deviceName() != null) {
                device.setDeviceName(challenge.deviceName());
            }
            device.setLastSignedInAt(Instant.now());
            deviceRepository.save(device);
            return found;
        });

        return authenticatedResponse(
                "AUTHENTICATED",
                "Xác thực thiết bị tin cậy và đăng nhập thành công",
                tokens,
                user,
                roles,
                challenge.deviceId()
        );
    }

    public ChallengeDto resendDeviceOtp(ResendChallengeRequest req) {
        OtpChallengeService.CreatedChallenge challenge = otpChallengeService.resendDeviceChallenge(req.challengeId().trim());
        return new ChallengeDto(
                challenge.challengeId(),
                null,
                challenge.expiresInSeconds(),
                appProperties.getOtp().getWebotpDomain(),
                appProperties.getOtp().isExposeDevCode() ? challenge.rawOtp() : null
        );
    }

    public AuthResponse refresh(RefreshTokenRequest req, String currentDeviceId) {
        KeycloakTokenResponse tokens = keycloakAuthClient.refreshToken(req.refreshToken().trim());
        Jwt jwt = jwtDecoder.decode(tokens.accessToken());
        UUID keycloakId = UUID.fromString(jwt.getSubject());
        String phone = jwt.getClaimAsString("preferred_username");
        List<String> roles = extractRoles(jwt);
        UserEntity user = findOrProvisionLocalUser(keycloakId, phone);

        return authenticatedResponse(
                "REFRESHED",
                "Làm mới phiên đăng nhập thành công",
                tokens,
                user,
                roles,
                currentDeviceId
        );
    }

    public void logout(LogoutRequest req) {
        keycloakAuthClient.logoutQuietly(req.refreshToken().trim());
    }

    public ChallengeDto forgotPassword(ForgotPasswordRequest req) {
        String phone = req.phoneNumber();
        KeycloakUserRepresentation kcUser = keycloakAdminClient.findUserByUsername(phone)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.USER_NOT_FOUND,
                        "Số điện thoại chưa được đăng ký trên hệ thống"
                ));

        OtpChallengeService.CreatedChallenge challenge = otpChallengeService.createPasswordResetChallenge(
                UUID.fromString(kcUser.id()),
                phone
        );
        return toChallengeDto(challenge, phone);
    }

    public void resetPassword(ResetPasswordRequest req) {
        OtpChallengeService.PasswordResetChallenge challenge = otpChallengeService.verifyPasswordResetChallenge(
                req.challengeId().trim(),
                req.otp().trim()
        );
        keycloakAdminClient.resetPassword(challenge.keycloakId(), req.newPassword());
        otpChallengeService.clearLoginFailures(challenge.phoneNumber());
    }

    public AuthResponse getMe(Jwt jwt, String currentDeviceId) {
        UserEntity user = resolveUserFromJwt(jwt);
        List<String> roles = extractRoles(jwt);
        return new AuthResponse(
                "AUTHENTICATED",
                null,
                "Bearer",
                null,
                null,
                null,
                null,
                buildUserSummary(user, roles),
                loadAccounts(user.getId()),
                loadDevices(user.getId(), currentDeviceId),
                null
        );
    }

    public List<DeviceDto> listDevices(Jwt jwt, String currentDeviceId) {
        UserEntity user = resolveUserFromJwt(jwt);
        return loadDevices(user.getId(), currentDeviceId);
    }

    public void revokeDevice(Jwt jwt, String targetDeviceId) {
        UserEntity user = resolveUserFromJwt(jwt);
        transactionTemplate.executeWithoutResult(status -> {
            DeviceEntity device = deviceRepository.findByUserIdAndDeviceId(user.getId(), targetDeviceId)
                    .orElseThrow(() -> new ApiException(ErrorCode.DEVICE_NOT_FOUND));
            device.setTrusted(false);
            deviceRepository.save(device);
        });
    }

    private UserEntity resolveUserFromJwt(Jwt jwt) {
        UUID keycloakId = UUID.fromString(jwt.getSubject());
        String phone = jwt.getClaimAsString("preferred_username");
        return findOrProvisionLocalUser(keycloakId, phone);
    }

    private UserEntity findOrProvisionLocalUser(UUID keycloakId, String phone) {
        Optional<UserEntity> byKeycloakId = userRepository.findByKeycloakId(keycloakId);
        if (byKeycloakId.isPresent()) {
            return byKeycloakId.get();
        }

        if (phone != null && !phone.isBlank()) {
            String normalizedPhone = PhoneNumberValidator.normalize(phone);
            Optional<UserEntity> byPhone = userRepository.findByPhoneNumber(normalizedPhone);
            if (byPhone.isPresent()) {
                return transactionTemplate.execute(status -> {
                    UserEntity existing = byPhone.get();
                    if (existing.getKeycloakId() == null) {
                        existing.setKeycloakId(keycloakId);
                        return userRepository.save(existing);
                    }
                    return existing;
                });
            }

            // Sync pre-existing Keycloak user (e.g. created directly in Keycloak Admin UI)
            Optional<KeycloakUserRepresentation> kcUser = keycloakAdminClient.findUserByUsername(normalizedPhone);
            String rawAttrPin = kcUser
                    .map(KeycloakUserRepresentation::attributes)
                    .map(attrs -> attrs != null ? attrs.get("pin_code_hash") : null)
                    .filter(list -> list != null && !list.isEmpty())
                    .map(List::getFirst)
                    .orElse(null);
            String pinHash = (rawAttrPin != null && !rawAttrPin.isBlank())
                    ? rawAttrPin
                    : passwordEncoder.encode(UUID.randomUUID().toString());

            return transactionTemplate.execute(status -> {
                UserEntity created = userRepository.save(UserEntity.builder()
                        .keycloakId(keycloakId)
                        .phoneNumber(normalizedPhone)
                        .fullName("Khách hàng Shanchi")
                        .passwordHash(KEYCLOAK_MANAGED_PLACEHOLDER)
                        .pinCodeHash(pinHash)
                        .status(UserStatus.ACTIVE)
                        .build());

                if (!accountRepository.existsByAccountNumber(normalizedPhone)) {
                    accountRepository.save(AccountEntity.builder()
                            .accountNumber(normalizedPhone)
                            .user(created)
                            .accountType(AccountType.PAYMENT)
                            .balance(BigDecimal.ZERO)
                            .currency("VND")
                            .status(AccountStatus.ACTIVE)
                            .build());
                }
                return created;
            });
        }

        throw new ApiException(ErrorCode.USER_NOT_FOUND);
    }

    private AuthResponse authenticatedResponse(
            String status,
            String message,
            KeycloakTokenResponse tokens,
            UserEntity user,
            List<String> roles,
            String currentDeviceId
    ) {
        return new AuthResponse(
                status,
                message,
                tokens.tokenType() != null ? tokens.tokenType() : "Bearer",
                tokens.accessToken(),
                tokens.refreshToken(),
                tokens.expiresIn(),
                tokens.refreshExpiresIn(),
                buildUserSummary(user, roles),
                loadAccounts(user.getId()),
                loadDevices(user.getId(), currentDeviceId),
                null
        );
    }

    private UserSummaryDto buildUserSummary(UserEntity user, List<String> roles) {
        Optional<EkycProfileEntity> ekyc = ekycProfileRepository.findByUserId(user.getId());
        String displayName = ekyc.map(EkycProfileEntity::getFullName)
                .orElse(user.getFullName() != null ? user.getFullName() : user.getPhoneNumber());
        int kycLevel = ekyc.map(EkycProfileEntity::getKycLevel).orElse(0);
        boolean nfcVerified = ekyc.map(EkycProfileEntity::isNfcVerified).orElse(false);

        return new UserSummaryDto(
                user.getId(),
                user.getKeycloakId(),
                user.getPhoneNumber(),
                displayName,
                user.getStatus().name(),
                kycLevel,
                nfcVerified,
                roles
        );
    }

    private List<AccountDto> loadAccounts(UUID userId) {
        return accountRepository.findAllByUserIdOrderByCreatedAtAsc(userId).stream()
                .map(acc -> new AccountDto(
                        acc.getAccountNumber(),
                        acc.getAccountType().name(),
                        acc.getBalance(),
                        acc.getCurrency(),
                        acc.getStatus().name(),
                        acc.getCreatedAt()
                ))
                .toList();
    }

    private List<DeviceDto> loadDevices(UUID userId, String currentDeviceId) {
        return deviceRepository.findAllByUserIdOrderByLastSignedInAtDesc(userId).stream()
                .map(dev -> new DeviceDto(
                        dev.getId(),
                        dev.getDeviceId(),
                        dev.getDeviceName(),
                        dev.isTrusted(),
                        currentDeviceId != null && currentDeviceId.equals(dev.getDeviceId()),
                        dev.getLastSignedInAt(),
                        dev.getCreatedAt()
                ))
                .toList();
    }

    private AuthResponse challengeResponse(
            String status,
            String message,
            OtpChallengeService.CreatedChallenge challenge,
            String phone
    ) {
        return new AuthResponse(
                status,
                message,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                toChallengeDto(challenge, phone)
        );
    }

    private ChallengeDto toChallengeDto(OtpChallengeService.CreatedChallenge challenge, String phone) {
        return new ChallengeDto(
                challenge.challengeId(),
                maskPhone(phone),
                challenge.expiresInSeconds(),
                appProperties.getOtp().getWebotpDomain(),
                appProperties.getOtp().isExposeDevCode() ? challenge.rawOtp() : null
        );
    }

    private String maskPhone(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.length() < 6) {
            return "******";
        }
        return phoneNumber.substring(0, 3) + "****" + phoneNumber.substring(phoneNumber.length() - 3);
    }

    private List<String> extractRoles(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaim("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> rawRoles)) {
            return List.of();
        }
        return rawRoles.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .sorted()
                .toList();
    }

    private String normalizeDeviceName(String deviceName) {
        if (deviceName == null || deviceName.isBlank()) {
            return "Web Browser";
        }
        String trimmed = deviceName.trim();
        return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
    }
}
