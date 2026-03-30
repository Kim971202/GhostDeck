package com.ghostdeck.session;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/sessions")
@RequiredArgsConstructor
public class SessionController {

    private final SessionService sessionService;

    @PostMapping
    public ResponseEntity<SessionCreateResponse> create(
            @RequestBody Map<String, Long> body, Authentication auth) {
        Long userId = (Long) auth.getPrincipal();
        Long deviceId = body.get("deviceId");
        return ResponseEntity.ok(sessionService.create(userId, deviceId));
    }

    @GetMapping("/{sessionId}")
    public ResponseEntity<SessionStatus> getStatus(
            @PathVariable String sessionId, Authentication auth) {
        Long userId = (Long) auth.getPrincipal();
        return ResponseEntity.ok(sessionService.getStatus(sessionId, userId));
    }

    @DeleteMapping("/{sessionId}")
    public ResponseEntity<Void> terminate(
            @PathVariable String sessionId, Authentication auth) {
        Long userId = (Long) auth.getPrincipal();
        sessionService.terminate(sessionId, userId);
        return ResponseEntity.noContent().build();
    }
}
