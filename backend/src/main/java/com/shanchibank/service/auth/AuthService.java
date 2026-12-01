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
    private static final String UNKNOWN_DEVICE_NAME = "Không xác định";
    private static final Set<String> INTERNAL_IDENTITY_ROLES = Set.of("offline_access", "uma_authorization");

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
        if (existingDevice.isPresent() && existingDevice.get().isTrusted()) {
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

        List<DeviceEntity> activeTrustedDevices = deviceRepository
                .findAllByUserIdAndTrustedTrueOrderByLastSignedInAtDesc(user.getId());
        if (!activeTrustedDevices.isEmpty()) {
            DeviceEntity currentTrusted = activeTrustedDevices.getFirst();
            String lastSignedInIso = currentTrusted.getLastSignedInAt() != null
                    ? currentTrusted.getLastSignedInAt().toString()
                    : null;
            OtpChallengeService.CreatedDeviceSwitchPending pending = otpChallengeService.createDeviceSwitchPending(
                    user.getId(),
                    keycloakId,
                    phone,
                    deviceId,
                    deviceName,
                    tokens.refreshToken(),
                    currentTrusted.getDeviceId(),
                    currentTrusted.getDeviceName(),
                    lastSignedInIso
            );
            return deviceSwitchPromptResponse(pending, currentTrusted, deviceName);
        }

        OtpChallengeService.CreatedChallenge challenge = otpChallengeService.createDeviceVerifyChallenge(
                user.getId(),
                keycloakId,
                phone,
                deviceId,
                deviceName,
                tokens.refreshToken(),
                "DEVICE_BINDING"
        );

        return challengeResponse(
                "DEVICE_VERIFICATION_REQUIRED",
                "Tài khoản chưa có thiết bị tin cậy. Vui lòng nhập mã OTP 6 chữ số để liên kết thiết bị này.",
                challenge,
                phone
        );
    }

    public AuthResponse confirmDeviceSwitch(DeviceSwitchConfirmationRequest req) {
        OtpChallengeService.DeviceSwitchPending pending =
                otpChallengeService.consumeDeviceSwitchPending(req.confirmationId().trim());

        OtpChallengeService.CreatedChallenge challenge;
        try {
            challenge = otpChallengeService.createDeviceVerifyChallenge(
                    pending.userId(),
                    pending.keycloakId(),
                    pending.phoneNumber(),
                    pending.deviceId(),
                    pending.deviceName(),
                    pending.refreshToken(),
                    "DEVICE_SWITCH",
                    true
            );
        } catch (RuntimeException ex) {
            keycloakAuthClient.logoutQuietly(pending.refreshToken());
            throw ex;
        }

        return challengeResponse(
                "DEVICE_VERIFICATION_REQUIRED",
                "Bước 1/2: Vui lòng nhập mã OTP 6 chữ số gửi về số điện thoại để tiếp tục chuyển sang thiết bị mới.",
                challenge,
                pending.phoneNumber()
        );
    }

    public void cancelDeviceSwitch(DeviceSwitchConfirmationRequest req) {
        otpChallengeService.popDeviceSwitchPendingQuietly(req.confirmationId().trim())
                .ifPresent(pending -> keycloakAuthClient.logoutQuietly(pending.refreshToken()));
    }

    private record VerifyDeviceTxResult(UserEntity user, boolean switchedFromOldDevice) {
    }

    public AuthResponse verifyDevice(VerifyDeviceRequest req) {
        OtpChallengeService.DeviceVerifyChallenge challenge = otpChallengeService.verifyDeviceChallenge(
                req.challengeId().trim(),
                req.otp().trim(),
                keycloakAuthClient::logoutQuietly
        );

        if (challenge.requiresOldDeviceCode()) {
            UserEntity user = userRepository.findById(challenge.userId())
                    .orElseThrow(() -> {
                        keycloakAuthClient.logoutQuietly(challenge.refreshToken());
                        return new ApiException(ErrorCode.USER_NOT_FOUND, "Không tìm thấy người dùng");
                    });
            if (user.getStatus() == UserStatus.BLOCKED) {
                keycloakAuthClient.logoutQuietly(challenge.refreshToken());
                throw new ApiException(ErrorCode.ACCOUNT_BLOCKED);
            }
            String currentDeviceName = deviceRepository
                    .findAllByUserIdAndTrustedTrueOrderByLastSignedInAtDesc(user.getId())
                    .stream()
                    .findFirst()
                    .map(d -> resolveDisplayDeviceName(d.getDeviceName()))
                    .orElse(UNKNOWN_DEVICE_NAME);

            OtpChallengeService.CreatedDeviceTransferChallenge transferChallenge =
                    otpChallengeService.createDeviceTransferVerifyChallenge(
                            challenge.userId(),
                            challenge.keycloakId(),
                            challenge.phoneNumber(),
                            challenge.deviceId(),
                            challenge.deviceName(),
                            challenge.refreshToken(),
                            currentDeviceName
                    );
            return deviceTransferChallengeResponse(transferChallenge);
        }

        return completeDeviceBindingAndRevokeOthers(
                challenge.userId(),
                challenge.keycloakId(),
                challenge.deviceId(),
                challenge.deviceName(),
                challenge.refreshToken()
        );
    }

    public AuthResponse verifyDeviceTransferCode(VerifyDeviceTransferRequest req) {
        OtpChallengeService.DeviceTransferVerifyChallenge pending =
                otpChallengeService.verifyOldDeviceTransferCode(
                        req.transferChallengeId().trim(),
                        req.transferCode().trim(),
                        keycloakAuthClient::logoutQuietly
                );
        return completeDeviceBindingAndRevokeOthers(
                pending.userId(),
                pending.keycloakId(),
                pending.deviceId(),
                pending.deviceName(),
                pending.refreshToken()
        );
    }

    public void cancelDeviceTransfer(CancelDeviceTransferRequest req) {
        otpChallengeService.cancelDeviceTransferVerifyQuietly(req.transferChallengeId().trim())
                .ifPresent(pending -> keycloakAuthClient.logoutQuietly(pending.refreshToken()));
    }

    public DeviceTransferCodeDto generateTransferCodeOnTrustedDevice(
            Jwt jwt,
            String currentDeviceId,
            GenerateTransferCodeRequest req
    ) {
        UserEntity user = resolveUserFromJwt(jwt);
        if (user.getStatus() == UserStatus.BLOCKED) {
            throw new ApiException(ErrorCode.ACCOUNT_BLOCKED);
        }
        if (currentDeviceId == null || currentDeviceId.isBlank()) {
            throw new ApiException(ErrorCode.DEVICE_NOT_TRUSTED);
        }
        String normalizedDeviceId = currentDeviceId.trim();
        assertSessionAndDeviceActive(jwt, user, normalizedDeviceId);

        otpChallengeService.assertPinNotLocked(user.getId());
        if (!passwordEncoder.matches(req.pinCode().trim(), user.getPinCodeHash())) {
            otpChallengeService.recordPinFailure(user.getId());
            throw new ApiException(ErrorCode.INVALID_PIN_CODE);
        }
        otpChallengeService.clearPinFailures(user.getId());

        OtpChallengeService.CreatedOldDeviceTransferCode created =
                otpChallengeService.createOldDeviceTransferCode(user.getId(), normalizedDeviceId);
        return new DeviceTransferCodeDto(created.rawCode(), created.expiresInSeconds(), created.expiresAt());
    }

    private AuthResponse completeDeviceBindingAndRevokeOthers(
            UUID userId,
            UUID keycloakId,
            String deviceId,
            String deviceName,
            String refreshToken
    ) {
        KeycloakTokenResponse tokens = keycloakAuthClient.refreshToken(refreshToken);
        Jwt jwt = jwtDecoder.decode(tokens.accessToken());
        List<String> roles = extractRoles(jwt);
        String newSid = extractSessionId(jwt);

        VerifyDeviceTxResult txResult;
        try {
            txResult = transactionTemplate.execute(status -> {
                UserEntity found = userRepository.findById(userId)
                        .orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND, "Không tìm thấy người dùng"));
                if (found.getStatus() == UserStatus.BLOCKED) {
                    throw new ApiException(ErrorCode.ACCOUNT_BLOCKED);
                }

                List<DeviceEntity> activeTrusted = deviceRepository
                        .findAllByUserIdAndTrustedTrueOrderByLastSignedInAtDesc(found.getId());
                List<DeviceEntity> toUnlink = activeTrusted.stream()
                        .filter(d -> !d.getDeviceId().equals(deviceId))
                        .toList();
                if (!toUnlink.isEmpty()) {
                    toUnlink.forEach(d -> d.setTrusted(false));
                    deviceRepository.saveAll(toUnlink);
                    deviceRepository.flush();
                }

                DeviceEntity device = deviceRepository.findByUserIdAndDeviceId(found.getId(), deviceId)
                        .orElseGet(() -> DeviceEntity.builder()
                                .user(found)
                                .deviceId(deviceId)
                                .build());
                device.setTrusted(true);
                if (deviceName != null) {
                    device.setDeviceName(deviceName);
                }
                device.setLastSignedInAt(Instant.now());
                deviceRepository.save(device);
                return new VerifyDeviceTxResult(found, !toUnlink.isEmpty());
            });
        } catch (RuntimeException ex) {
            keycloakAuthClient.logoutQuietly(tokens.refreshToken());
            throw ex;
        }

        List<String> revokedSids = keycloakAdminClient.revokeOtherUserSessionsQuietly(keycloakId, newSid);
        long revokeTtl = tokens.expiresIn() != null ? Math.max(tokens.expiresIn(), 900L) : 900L;
        otpChallengeService.markSessionsRevoked(revokedSids, revokeTtl);

        String message = txResult.switchedFromOldDevice()
                ? "Đã liên kết thiết bị mới, hủy liên kết thiết bị cũ và đăng nhập thành công"
                : "Xác thực thiết bị tin cậy và đăng nhập thành công";

        return authenticatedResponse(
                "AUTHENTICATED",
                message,
                tokens,
                txResult.user(),
                roles,
                deviceId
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
        String refreshToken = req.refreshToken().trim();
        if (currentDeviceId == null || currentDeviceId.isBlank()) {
            keycloakAuthClient.logoutQuietly(refreshToken);
            throw new ApiException(ErrorCode.DEVICE_NOT_TRUSTED);
        }
        String normalizedDeviceId = currentDeviceId.trim();

        KeycloakTokenResponse tokens = keycloakAuthClient.refreshToken(refreshToken);
        Jwt jwt = jwtDecoder.decode(tokens.accessToken());
        if (otpChallengeService.isSessionRevoked(extractSessionId(jwt))) {
            keycloakAuthClient.logoutQuietly(tokens.refreshToken());
            throw new ApiException(ErrorCode.DEVICE_NOT_TRUSTED);
        }

        UUID keycloakId = UUID.fromString(jwt.getSubject());
        String phone = jwt.getClaimAsString("preferred_username");
        List<String> roles = extractRoles(jwt);
        UserEntity user = findOrProvisionLocalUser(keycloakId, phone);
        if (user.getStatus() == UserStatus.BLOCKED) {
            keycloakAuthClient.logoutQuietly(tokens.refreshToken());
            throw new ApiException(ErrorCode.ACCOUNT_BLOCKED);
        }

        if (!isDeviceTrusted(user.getId(), normalizedDeviceId)) {
            keycloakAuthClient.logoutQuietly(tokens.refreshToken());
            throw new ApiException(ErrorCode.DEVICE_NOT_TRUSTED);
        }

        return authenticatedResponse(
                "REFRESHED",
                "Làm mới phiên đăng nhập thành công",
                tokens,
                user,
                roles,
                normalizedDeviceId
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
        assertSessionAndDeviceActive(jwt, user, currentDeviceId);
        List<String> roles = extractRoles(jwt);
        PendingTransferNoticeDto pendingTransfer = otpChallengeService.getPendingTransferNotice(user.getId())
                .map(n -> new PendingTransferNoticeDto(
                        resolveDisplayDeviceName(n.newDeviceName()),
                        n.requestedAt(),
                        n.expiresInSeconds()
                ))
                .orElse(null);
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
                null,
                null,
                null,
                pendingTransfer
        );
    }

    public List<DeviceDto> listDevices(Jwt jwt, String currentDeviceId) {
        UserEntity user = resolveUserFromJwt(jwt);
        assertSessionAndDeviceActive(jwt, user, currentDeviceId);
        return loadDevices(user.getId(), currentDeviceId);
    }

    public void revokeDevice(Jwt jwt, String currentDeviceId, String targetDeviceRef) {
        UserEntity user = resolveUserFromJwt(jwt);
        assertSessionAndDeviceActive(jwt, user, currentDeviceId);
        if (targetDeviceRef == null || targetDeviceRef.isBlank()) {
            throw new ApiException(ErrorCode.DEVICE_NOT_FOUND);
        }
        String normalizedTarget = targetDeviceRef.trim();
        transactionTemplate.executeWithoutResult(status -> {
            DeviceEntity device = findUserDeviceByIdOrDeviceId(user.getId(), normalizedTarget)
                    .orElseThrow(() -> new ApiException(ErrorCode.DEVICE_NOT_FOUND));
            device.setTrusted(false);
            deviceRepository.save(device);
        });
    }

    private Optional<DeviceEntity> findUserDeviceByIdOrDeviceId(UUID userId, String targetRef) {
        try {
            UUID recordId = UUID.fromString(targetRef);
            Optional<DeviceEntity> byId = deviceRepository.findByIdAndUserId(recordId, userId);
            if (byId.isPresent()) {
                return byId;
            }
        } catch (IllegalArgumentException ignored) {
            // Fall back to deviceId lookup for non-UUID API callers
        }
        return deviceRepository.findByUserIdAndDeviceId(userId, targetRef);
    }

    private void assertSessionAndDeviceActive(Jwt jwt, UserEntity user, String currentDeviceId) {
        String sid = extractSessionId(jwt);
        if (otpChallengeService.isSessionRevoked(sid)) {
            throw new ApiException(
                    ErrorCode.DEVICE_NOT_TRUSTED,
                    "Phiên đăng nhập trên thiết bị này đã bị hủy do tài khoản đã chuyển sang thiết bị khác."
            );
        }
        if (currentDeviceId != null && !currentDeviceId.isBlank()
                && !isDeviceTrusted(user.getId(), currentDeviceId.trim())) {
            throw new ApiException(ErrorCode.DEVICE_NOT_TRUSTED);
        }
    }

    private boolean isDeviceTrusted(UUID userId, String deviceId) {
        return deviceRepository.findByUserIdAndDeviceId(userId, deviceId)
                .map(DeviceEntity::isTrusted)
                .orElse(false);
    }

    private String extractSessionId(Jwt jwt) {
        if (jwt == null) {
            return null;
        }
        String sid = jwt.getClaimAsString("sid");
        if (sid != null && !sid.isBlank()) {
            return sid;
        }
        String sessionState = jwt.getClaimAsString("session_state");
        return (sessionState != null && !sessionState.isBlank()) ? sessionState : null;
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
                null,
                null,
                null,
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
                        resolveDisplayDeviceName(dev.getDeviceName()),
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
                toChallengeDto(challenge, phone),
                null,
                null,
                null
        );
    }

    private AuthResponse deviceSwitchPromptResponse(
            OtpChallengeService.CreatedDeviceSwitchPending pending,
            DeviceEntity currentTrusted,
            String newDeviceName
    ) {
        return new AuthResponse(
                "DEVICE_SWITCH_CONFIRMATION_REQUIRED",
                "Tài khoản đang được liên kết với một thiết bị khác. Bạn có muốn chuyển sang thiết bị mới và hủy liên kết thiết bị cũ không?",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                new DeviceSwitchPromptDto(
                        pending.confirmationId(),
                        pending.expiresInSeconds(),
                        new DeviceSwitchPromptDto.DeviceInfo(
                                resolveDisplayDeviceName(currentTrusted.getDeviceName()),
                                currentTrusted.getLastSignedInAt()
                        ),
                        new DeviceSwitchPromptDto.DeviceInfo(
                                resolveDisplayDeviceName(newDeviceName),
                                null
                        )
                ),
                null,
                null
        );
    }

    private AuthResponse deviceTransferChallengeResponse(
            OtpChallengeService.CreatedDeviceTransferChallenge transferChallenge
    ) {
        return new AuthResponse(
                "DEVICE_TRANSFER_CODE_REQUIRED",
                "Bước 2/2: Vui lòng lấy mã xác thực từ thiết bị cũ để hoàn tất chuyển đổi thiết bị.",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                new DeviceTransferChallengeDto(
                        transferChallenge.transferChallengeId(),
                        transferChallenge.expiresInSeconds(),
                        resolveDisplayDeviceName(transferChallenge.currentDeviceName()),
                        resolveDisplayDeviceName(transferChallenge.newDeviceName())
                ),
                null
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
                .filter(this::isUserFacingRole)
                .sorted()
                .toList();
    }

    private boolean isUserFacingRole(String role) {
        return !role.isBlank()
                && !INTERNAL_IDENTITY_ROLES.contains(role)
                && !role.startsWith("default-roles-");
    }

    private String normalizeDeviceName(String deviceName) {
        if (deviceName == null || deviceName.isBlank()) {
            return null;
        }
        String trimmed = deviceName.trim();
        return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
    }

    private String resolveDisplayDeviceName(String deviceName) {
        if (deviceName == null || deviceName.isBlank()) {
            return UNKNOWN_DEVICE_NAME;
        }
        return deviceName.trim();
    }
}
