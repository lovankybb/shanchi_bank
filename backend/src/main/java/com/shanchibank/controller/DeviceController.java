package com.shanchibank.controller;

import com.shanchibank.dto.auth.DeviceDto;
import com.shanchibank.dto.auth.DeviceTransferCodeDto;
import com.shanchibank.dto.auth.GenerateTransferCodeRequest;
import com.shanchibank.i18n.MessageResolver;
import com.shanchibank.service.auth.AuthService;
import jakarta.validation.Valid;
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
    private final MessageResolver messageResolver;

    @GetMapping
    public ResponseEntity<List<DeviceDto>> listDevices(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Device-Id", required = false) String currentDeviceId
    ) {
        return ResponseEntity.ok(authService.listDevices(jwt, currentDeviceId));
    }

    @PostMapping("/transfer-code")
    public ResponseEntity<DeviceTransferCodeDto> generateTransferCode(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Device-Id", required = false) String currentDeviceId,
            @Valid @RequestBody GenerateTransferCodeRequest request
    ) {
        return ResponseEntity.ok(authService.generateTransferCodeOnTrustedDevice(jwt, currentDeviceId, request));
    }

    @DeleteMapping("/{deviceId}")
    public ResponseEntity<Map<String, String>> revokeDevice(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Device-Id", required = false) String currentDeviceId,
            @PathVariable("deviceId") String targetDeviceRef
    ) {
        authService.revokeDevice(jwt, currentDeviceId, targetDeviceRef);
        return ResponseEntity.ok(Map.of("message", messageResolver.get("response.device.revoked")));
    }
}
