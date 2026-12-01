package com.shanchibank.controller;

import com.shanchibank.config.AppProperties;
import com.shanchibank.config.SecurityConfig;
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
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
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
}
