package com.muldeum.backend.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record AvailabilityResponse(
        @Schema(description = "true: 사용 가능, false: 이미 사용 중. 저장 시 다시 검사함", example = "true")
        boolean available) {
}
