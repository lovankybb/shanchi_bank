package com.shanchibank.controller;

import com.shanchibank.config.AppProperties;
import com.shanchibank.config.SecurityConfig;
import com.shanchibank.dto.auth.AuthResponse;
import com.shanchibank.dto.auth.ChallengeDto;
import com.shanchibank.dto.auth.DeviceDto;
import com.shanchibank.dto.auth.DeviceSwitchPromptDto;
import com.shanchibank.dto.auth.DeviceTransferChallengeDto;
import com.shanchibank.dto.auth.UserSummaryDto;
import com.shanchibank.exception.ApiException;
import com.shanchibank.exception.ErrorCode;
import com.shanchibank.service.auth.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
@EnableConfigurationProperties(AppProperties.class)
class AuthControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void registerRejectsWeakPasswordAndBadPin() throws Exception {
        String body = """
                {
                  "phoneNumber": "0912345678",
                  "fullName": "Nguyen Van A",
                  "password": "weak",
                  "pinCode": "12",
                  "deviceId": "dev-1234"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.password").exists())
                .andExpect(jsonPath("$.fieldErrors.pinCode").exists());
    }

    @Test
    void loginRejectsInvalidPhoneViaValidPhoneNumberAnnotation() throws Exception {
        String body = """
                {
                  "phoneNumber": "0123456789",
                  "password": "StrongPass!1",
                  "deviceId": "dev-1234"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.phoneNumber").exists());
    }

    @Test
    void apiExceptionUsesErrorCodeEnumStatusCodeAndMessage() throws Exception {
        when(authService.login(any())).thenThrow(new ApiException(ErrorCode.INVALID_CREDENTIALS));

        String body = """
                {
                  "phoneNumber": "0912345678",
                  "password": "WrongPassword!1",
                  "deviceId": "dev-1234"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.message").value(ErrorCode.INVALID_CREDENTIALS.getDefaultMessage()));
    }

    @Test
    void registerVerifyAndLoginVerifyEndpointsArePublicAndValidateOtpFormat() throws Exception {
        String badOtpBody = """
                {
                  "challengeId": "chal-1",
                  "otp": "12"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badOtpBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.otp").exists());

        mockMvc.perform(post("/api/v1/auth/login/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badOtpBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.otp").exists());
    }

    @Test
    void meEndpointRequiresJwtAndReturnsUserWhenAuthenticated() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());

        UUID deviceRecordId = UUID.randomUUID();
        when(authService.getMe(any(), any())).thenReturn(new AuthResponse(
                "AUTHENTICATED", null, "Bearer", null, null, null, null,
                new UserSummaryDto(UUID.randomUUID(), UUID.randomUUID(), "0912345678", "Nguyen Van A", "ACTIVE", 0, false, List.of("CUSTOMER")),
                List.of(),
                List.of(new DeviceDto(deviceRecordId, "Không xác định", true, true, null, null)),
                null, null, null, null
        ));

        mockMvc.perform(get("/api/v1/auth/me").with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.phoneNumber").value("0912345678"))
                .andExpect(jsonPath("$.devices[0].id").value(deviceRecordId.toString()))
                .andExpect(jsonPath("$.devices[0].deviceName").value("Không xác định"))
                .andExpect(jsonPath("$.devices[0].deviceId").doesNotExist());
    }

    @Test
    void loginReturnsAcceptedWhenDeviceSwitchConfirmationIsRequired() throws Exception {
        DeviceSwitchPromptDto prompt = new DeviceSwitchPromptDto(
                "confirm-1",
                300L,
                new DeviceSwitchPromptDto.DeviceInfo("Chrome", null),
                new DeviceSwitchPromptDto.DeviceInfo("Safari", null)
        );
        when(authService.login(any())).thenReturn(new AuthResponse(
                "DEVICE_SWITCH_CONFIRMATION_REQUIRED",
                "Confirm switch?",
                null, null, null, null, null, null, null, null, null,
                prompt, null, null
        ));

        String body = """
                {
                  "phoneNumber": "0912345678",
                  "password": "StrongPass!1",
                  "deviceId": "new-dev",
                  "deviceName": "Safari"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("DEVICE_SWITCH_CONFIRMATION_REQUIRED"))
                .andExpect(jsonPath("$.deviceSwitch.confirmationId").value("confirm-1"))
                .andExpect(jsonPath("$.deviceSwitch.currentDevice.deviceName").value("Chrome"))
                .andExpect(jsonPath("$.deviceSwitch.newDevice.deviceName").value("Safari"))
                .andExpect(jsonPath("$.deviceSwitch.currentDevice.deviceId").doesNotExist())
                .andExpect(jsonPath("$.deviceSwitch.newDevice.deviceId").doesNotExist());
    }

    @Test
    void deviceSwitchConfirmCancelAndTransferEndpointsWorkAndValidatePayload() throws Exception {
        String emptyBody = """
                {
                  "confirmationId": ""
                }
                """;

        mockMvc.perform(post("/api/v1/auth/login/device-switch/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(emptyBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.confirmationId").exists());

        mockMvc.perform(post("/api/v1/auth/login/device-switch/cancel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmationId\":\"confirm-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists());

        when(authService.verifyDevice(any())).thenReturn(new AuthResponse(
                "DEVICE_TRANSFER_CODE_REQUIRED",
                "Step 2",
                null, null, null, null, null, null, null, null, null, null,
                new DeviceTransferChallengeDto("transfer-1", 300L, "Chrome", "Safari"),
                null
        ));
        mockMvc.perform(post("/api/v1/auth/login/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challengeId\":\"chal-1\",\"otp\":\"123456\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("DEVICE_TRANSFER_CODE_REQUIRED"))
                .andExpect(jsonPath("$.deviceTransfer.transferChallengeId").value("transfer-1"));

        mockMvc.perform(post("/api/v1/auth/login/device-switch/verify-transfer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transferChallengeId\":\"transfer-1\",\"transferCode\":\"12\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.transferCode").exists());

        mockMvc.perform(post("/api/v1/auth/login/device-switch/cancel-transfer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transferChallengeId\":\"transfer-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void registerValidatesTenDigitDesiredAccountNumberAndAllowsOptionalBlank() throws Exception {
        String badAccountLengthBody = """
                {
                  "phoneNumber": "0912345678",
                  "fullName": "Nguyen Van A",
                  "password": "StrongPass!1",
                  "pinCode": "123456",
                  "deviceId": "dev-1234",
                  "accountNumber": "123456"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badAccountLengthBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.accountNumber")
                        .value("Số tài khoản mong muốn phải gồm đúng 10 chữ số."));

        String badAccountAlphaBody = """
                {
                  "phoneNumber": "0912345678",
                  "fullName": "Nguyen Van A",
                  "password": "StrongPass!1",
                  "pinCode": "123456",
                  "deviceId": "dev-1234",
                  "accountNumber": "ABC1234567"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register")
                        .header("Accept-Language", "en-US")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badAccountAlphaBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.accountNumber")
                        .value("Desired account number must be exactly 10 digits."));

        when(authService.register(any())).thenReturn(new AuthResponse(
                "REGISTER_OTP_REQUIRED", "OTP sent",
                null, null, null, null, null, null, null, null, null, null, null, null
        ));

        String validTenDigitBody = """
                {
                  "phoneNumber": "0912345678",
                  "fullName": "Nguyen Van A",
                  "password": "StrongPass!1",
                  "pinCode": "123456",
                  "deviceId": "dev-1234",
                  "accountNumber": "8888666699"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validTenDigitBody))
                .andExpect(status().isAccepted());

        String blankAccountBody = """
                {
                  "phoneNumber": "0912345678",
                  "fullName": "Nguyen Van A",
                  "password": "StrongPass!1",
                  "pinCode": "123456",
                  "deviceId": "dev-1234",
                  "accountNumber": ""
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(blankAccountBody))
                .andExpect(status().isAccepted());
    }

    @Test
    void validationErrorsInterpolateParamsHandleBlankDeterministicallyAndRespectAcceptLanguage() throws Exception {
        String emptyPasswordAndShortName = """
                {
                  "phoneNumber": "0912345678",
                  "fullName": "A",
                  "password": "",
                  "pinCode": "123456",
                  "deviceId": "dev-1234"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register")
                        .header("Accept-Language", "fr")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(emptyPasswordAndShortName))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Thông tin cung cấp chưa hợp lệ. Quý khách vui lòng kiểm tra lại."))
                .andExpect(jsonPath("$.fieldErrors.password").value("Vui lòng nhập mật khẩu."))
                .andExpect(jsonPath("$.fieldErrors.fullName").value("Họ và tên cần có độ dài từ 2 đến 100 ký tự."));

        mockMvc.perform(post("/api/v1/auth/register")
                        .header("Accept-Language", "en")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(emptyPasswordAndShortName))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The provided information is invalid. Please review and try again."))
                .andExpect(jsonPath("$.fieldErrors.password").value("Please enter your password."))
                .andExpect(jsonPath("$.fieldErrors.fullName").value("Full name must be between 2 and 100 characters."));
    }

    @Test
    void apiExceptionsAndControllerMessagesSupportAcceptLanguageWithFormattedArgs() throws Exception {
        when(authService.login(any())).thenThrow(new ApiException(ErrorCode.INVALID_CREDENTIALS));

        String loginBody = """
                {
                  "phoneNumber": "0912345678",
                  "password": "WrongPassword!1",
                  "deviceId": "dev-1234"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/login")
                        .header("Accept-Language", "en")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.message").value("Incorrect phone number or password. Please check and try again."));

        when(authService.verifyDevice(any()))
                .thenThrow(ApiException.of(ErrorCode.INVALID_OTP, "error.otp.invalid_remaining", 3));

        mockMvc.perform(post("/api/v1/auth/login/verify")
                        .header("Accept-Language", "en")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challengeId\":\"chal-1\",\"otp\":\"123456\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_OTP"))
                .andExpect(jsonPath("$.message").value("The OTP verification code is incorrect. You have 3 attempts remaining."));

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Accept-Language", "en")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"ref-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Signed out successfully."));
    }

    @Test
    void registerCreatedLoginAuthenticatedAndResendRefreshForgotResetEndpointsWorkAndValidate() throws Exception {
        when(authService.register(any())).thenReturn(new AuthResponse(
                "REGISTERED", "OK", "Bearer", "acc", "ref", 300L, 1800L,
                null, null, null, null, null, null, null
        ));
        String validRegister = """
                {
                  "phoneNumber": "0912345678",
                  "fullName": "Nguyen Van A",
                  "password": "StrongPass!1",
                  "pinCode": "123456",
                  "deviceId": "dev-1234"
                }
                """;
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRegister))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REGISTERED"));

        when(authService.login(any())).thenReturn(new AuthResponse(
                "AUTHENTICATED", "OK", "Bearer", "acc", "ref", 300L, 1800L,
                null, null, null, null, null, null, null
        ));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"0912345678\",\"password\":\"StrongPass!1\",\"deviceId\":\"dev-1234\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUTHENTICATED"));

        when(authService.login(any())).thenReturn(new AuthResponse(
                "DEVICE_VERIFICATION_REQUIRED", "OTP", null, null, null, null, null,
                null, null, null, new ChallengeDto("chal-1", "091****678", 300L, "localhost", null),
                null, null, null
        ));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"0912345678\",\"password\":\"StrongPass!1\",\"deviceId\":\"dev-1234\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.challenge.challengeId").value("chal-1"));

        mockMvc.perform(post("/api/v1/auth/register/resend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challengeId\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.challengeId").exists());

        when(authService.resendRegistrationOtp(any()))
                .thenReturn(new ChallengeDto("chal-reg", null, 300L, "localhost", null));
        mockMvc.perform(post("/api/v1/auth/register/resend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challengeId\":\"chal-reg\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.challengeId").value("chal-reg"));

        when(authService.resendDeviceOtp(any()))
                .thenReturn(new ChallengeDto("chal-dev", null, 300L, "localhost", null));
        mockMvc.perform(post("/api/v1/auth/login/resend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challengeId\":\"chal-dev\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.challengeId").value("chal-dev"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.refreshToken").exists());

        when(authService.refresh(any(), eq("dev-1")))
                .thenReturn(new AuthResponse("REFRESHED", "OK", "Bearer", "acc-2", "ref-2", 300L, 1800L,
                        null, null, null, null, null, null, null));
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Device-Id", "dev-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"ref-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFRESHED"));

        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.refreshToken").exists());
        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"ref-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Đăng xuất thành công."));

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"0123456789\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.phoneNumber").exists());

        when(authService.forgotPassword(any()))
                .thenReturn(new ChallengeDto("chal-fp", "091****678", 300L, "localhost", null));
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"0912345678\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.challengeId").value("chal-fp"));

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challengeId\":\"\",\"otp\":\"12\",\"newPassword\":\"weak\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.challengeId").exists())
                .andExpect(jsonPath("$.fieldErrors.otp").exists())
                .andExpect(jsonPath("$.fieldErrors.newPassword").exists());

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challengeId\":\"chal-fp\",\"otp\":\"123456\",\"newPassword\":\"StrongPass!1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Đặt lại mật khẩu thành công."));

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .header("Accept-Language", "en")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challengeId\":\"chal-fp\",\"otp\":\"123456\",\"newPassword\":\"StrongPass!1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Password reset successfully."));

        mockMvc.perform(post("/api/v1/auth/login/device-switch/cancel")
                        .header("Accept-Language", "en")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmationId\":\"confirm-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Device switch request has been cancelled."));

        mockMvc.perform(post("/api/v1/auth/login/device-switch/cancel-transfer")
                        .header("Accept-Language", "en")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transferChallengeId\":\"transfer-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Device transfer process has been cancelled."));

        verify(authService).refresh(any(), eq("dev-1"));
    }
}
