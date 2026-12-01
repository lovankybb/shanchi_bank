package com.shanchibank.controller;

import com.shanchibank.dto.auth.*;
import com.shanchibank.i18n.MessageResolver;
import com.shanchibank.service.auth.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final MessageResolver messageResolver;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        AuthResponse response = authService.register(request);
        if ("REGISTER_OTP_REQUIRED".equals(response.status())) {
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/register/verify")
    public ResponseEntity<AuthResponse> verifyRegistration(@Valid @RequestBody VerifyDeviceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.verifyRegistration(request));
    }

    @PostMapping("/register/resend")
    public ResponseEntity<ChallengeDto> resendRegistrationOtp(@Valid @RequestBody ResendChallengeRequest request) {
        return ResponseEntity.ok(authService.resendRegistrationOtp(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse response = authService.login(request);
        if ("DEVICE_VERIFICATION_REQUIRED".equals(response.status())
                || "DEVICE_SWITCH_CONFIRMATION_REQUIRED".equals(response.status())) {
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping({"/login/device-switch/confirm", "/device/switch/confirm"})
    public ResponseEntity<AuthResponse> confirmDeviceSwitch(@Valid @RequestBody DeviceSwitchConfirmationRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(authService.confirmDeviceSwitch(request));
    }

    @PostMapping({"/login/device-switch/cancel", "/device/switch/cancel"})
    public ResponseEntity<Map<String, String>> cancelDeviceSwitch(@Valid @RequestBody DeviceSwitchConfirmationRequest request) {
        authService.cancelDeviceSwitch(request);
        return ResponseEntity.ok(Map.of("message", messageResolver.get("response.deviceSwitch.cancelled")));
    }

    @PostMapping({"/login/verify", "/device/verify"})
    public ResponseEntity<AuthResponse> verifyDevice(@Valid @RequestBody VerifyDeviceRequest request) {
        AuthResponse response = authService.verifyDevice(request);
        if ("DEVICE_TRANSFER_CODE_REQUIRED".equals(response.status())) {
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping({"/login/device-switch/verify-transfer", "/device/switch/verify-transfer"})
    public ResponseEntity<AuthResponse> verifyDeviceTransfer(@Valid @RequestBody VerifyDeviceTransferRequest request) {
        return ResponseEntity.ok(authService.verifyDeviceTransferCode(request));
    }

    @PostMapping({"/login/device-switch/cancel-transfer", "/device/switch/cancel-transfer"})
    public ResponseEntity<Map<String, String>> cancelDeviceTransfer(@Valid @RequestBody CancelDeviceTransferRequest request) {
        authService.cancelDeviceTransfer(request);
        return ResponseEntity.ok(Map.of("message", messageResolver.get("response.deviceTransfer.cancelled")));
    }

    @PostMapping({"/login/resend", "/device/resend"})
    public ResponseEntity<ChallengeDto> resendDeviceOtp(@Valid @RequestBody ResendChallengeRequest request) {
        return ResponseEntity.ok(authService.resendDeviceOtp(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            @Valid @RequestBody RefreshTokenRequest request,
            @RequestHeader(value = "X-Device-Id", required = false) String currentDeviceId
    ) {
        return ResponseEntity.ok(authService.refresh(request, currentDeviceId));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(@Valid @RequestBody LogoutRequest request) {
        authService.logout(request);
        return ResponseEntity.ok(Map.of("message", messageResolver.get("response.auth.loggedOut")));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ChallengeDto> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return ResponseEntity.ok(authService.forgotPassword(request));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(Map.of("message", messageResolver.get("response.auth.passwordResetSuccess")));
    }

    @GetMapping("/me")
    public ResponseEntity<AuthResponse> me(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Device-Id", required = false) String currentDeviceId
    ) {
        return ResponseEntity.ok(authService.getMe(jwt, currentDeviceId));
    }
}
