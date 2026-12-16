package com.muldeum.backend.health.controller;

import com.muldeum.backend.health.dto.HealthResponse;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    @Operation(summary = "서버 상태 확인")
    @GetMapping("/health")
    public HealthResponse health() {
        return new HealthResponse("ok");
    }
}
