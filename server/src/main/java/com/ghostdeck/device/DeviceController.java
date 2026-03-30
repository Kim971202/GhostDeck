package com.ghostdeck.device;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/devices")
@RequiredArgsConstructor
public class DeviceController {

    private final DeviceService deviceService;

    @PostMapping("/code")
    public ResponseEntity<Map<String, String>> issueCode(Authentication auth) {
        Long userId = (Long) auth.getPrincipal();
        String code = deviceService.issueRegistrationCode(userId);
        return ResponseEntity.ok(Map.of("code", code));
    }

    @PostMapping("/register")
    public ResponseEntity<DeviceRegistrationResponse> register(@RequestBody DeviceRegistrationRequest request) {
        return ResponseEntity.ok(deviceService.register(request));
    }

    @GetMapping
    public ResponseEntity<List<DeviceInfo>> list(Authentication auth) {
        Long userId = (Long) auth.getPrincipal();
        return ResponseEntity.ok(deviceService.listDevices(userId));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, Authentication auth) {
        Long userId = (Long) auth.getPrincipal();
        deviceService.deleteDevice(id, userId);
        return ResponseEntity.noContent().build();
    }
}
