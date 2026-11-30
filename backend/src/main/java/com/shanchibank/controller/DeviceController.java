package com.shanchibank.controller;

import com.shanchibank.dto.auth.DeviceDto;
import com.shanchibank.service.auth.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/devices")
@RequiredArgsConstructor
public class DeviceController {

    private final AuthService authService;

    @GetMapping
    public ResponseEntity<List<DeviceDto>> listDevices(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Device-Id", required = false) String currentDeviceId
    ) {
        return ResponseEntity.ok(authService.listDevices(jwt, currentDeviceId));
    }

    @DeleteMapping("/{deviceId}")
    public ResponseEntity<Map<String, String>> revokeDevice(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Device-Id", required = false) String currentDeviceId,
            @PathVariable("deviceId") String targetDeviceRef
    ) {
        authService.revokeDevice(jwt, currentDeviceId, targetDeviceRef);
        return ResponseEntity.ok(Map.of("message", "Đã thu hồi thiết bị tin cậy"));
    }
}
