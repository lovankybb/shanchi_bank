package com.shanchibank.controller;

import com.shanchibank.config.AppProperties;
import com.shanchibank.config.SecurityConfig;
import com.shanchibank.dto.auth.DeviceDto;
import com.shanchibank.dto.auth.DeviceTransferCodeDto;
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

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DeviceController.class)
@Import(SecurityConfig.class)
@EnableConfigurationProperties(AppProperties.class)
class DeviceControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void generateTransferCodeRequiresJwtValidatesPinAndReturnsCode() throws Exception {
        mockMvc.perform(post("/api/v1/devices/transfer-code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pinCode\":\"123456\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/devices/transfer-code")
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString())))
                        .header("X-Device-Id", "dev-old")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pinCode\":\"12\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.pinCode").exists());

        when(authService.generateTransferCodeOnTrustedDevice(any(), eq("dev-old"), any()))
                .thenReturn(new DeviceTransferCodeDto("654321", 300L, Instant.parse("2026-11-30T09:00:00Z")));

        mockMvc.perform(post("/api/v1/devices/transfer-code")
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString())))
                        .header("X-Device-Id", "dev-old")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pinCode\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("654321"))
                .andExpect(jsonPath("$.expiresInSeconds").value(300));
    }

    @Test
    void revokeDeviceAndValidationMessagesRespectAcceptLanguage() throws Exception {
        mockMvc.perform(post("/api/v1/devices/transfer-code")
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString())))
                        .header("X-Device-Id", "dev-old")
                        .header("Accept-Language", "en")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pinCode\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.pinCode").value("Please enter your Smart OTP PIN."));

        mockMvc.perform(delete("/api/v1/devices/dev-target")
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString())))
                        .header("X-Device-Id", "dev-old"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Đã hủy liên kết thiết bị tin cậy."));

        mockMvc.perform(delete("/api/v1/devices/dev-target")
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString())))
                        .header("X-Device-Id", "dev-old")
                        .header("Accept-Language", "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Trusted device has been unlinked."));

        mockMvc.perform(delete("/api/v1/devices/dev-target"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/devices"))
                .andExpect(status().isUnauthorized());

        UUID devRecordId = UUID.randomUUID();
        when(authService.listDevices(any(), eq("dev-old"))).thenReturn(List.of(
                new DeviceDto(devRecordId, "Chrome", true, true, Instant.parse("2026-11-30T08:00:00Z"), Instant.parse("2026-11-29T08:00:00Z"))
        ));

        mockMvc.perform(get("/api/v1/devices")
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString())))
                        .header("X-Device-Id", "dev-old"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(devRecordId.toString()))
                .andExpect(jsonPath("$[0].deviceName").value("Chrome"))
                .andExpect(jsonPath("$[0].currentDevice").value(true));
    }
}
