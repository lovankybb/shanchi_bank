package com.shanchibank.controller;

import com.shanchibank.config.AppProperties;
import com.shanchibank.config.SecurityConfig;
import com.shanchibank.dto.auth.AuthResponse;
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
}
