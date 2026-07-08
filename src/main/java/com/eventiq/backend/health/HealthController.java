package com.eventiq.backend.health;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lightweight, unauthenticated connectivity check, per Section 8: "expose a
 * lightweight /api/v1/health endpoint (no auth) the frontend/devops can use
 * to confirm connectivity during initial wiring." Deliberately does not
 * check DB/Redis connectivity — that's what /actuator/health is for; this
 * endpoint is purely "is the API reachable at all".
 */
@RestController
@Tag(name = "Health", description = "Unauthenticated connectivity check")
public class HealthController {

    @GetMapping("/api/v1/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "service", "eventiq-backend",
                "timestamp", Instant.now().toString()
        );
    }
}
