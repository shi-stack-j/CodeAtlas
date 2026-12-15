package com.codeatlas.controller;

import com.codeatlas.dto.HealthResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * Exposes service liveness and operational metadata endpoints.
 */
@RestController
@RequestMapping("/api/v1")
public class HealthController {

    private final String applicationName;
    private final String applicationVersion;
    private final String applicationPhase;

    public HealthController(
            @Value("${spring.application.name:codeatlas-backend}") String applicationName,
            @Value("${app.version:0.2.0}") String applicationVersion,
            @Value("${app.phase:production}") String applicationPhase
    ) {
        this.applicationName = applicationName;
        this.applicationVersion = applicationVersion;
        this.applicationPhase = applicationPhase;
    }

    @GetMapping("/health")
    public ResponseEntity<HealthResponse> getHealth() {
        HealthResponse response = new HealthResponse(
                "UP",
                applicationName,
                applicationVersion,
                applicationPhase,
                Instant.now()
        );
        return ResponseEntity.ok(response);
    }
}
