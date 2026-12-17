package com.muldeum.backend.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record LoginResponse(
        @Schema(description = "물듦 서비스 액세스 토큰") String accessToken,
        @Schema(example = "Bearer") String tokenType,
        @Schema(description = "유효 시간, 초 단위", example = "3600") long expiresIn,
        @Schema(description = "true이면 닉네임 설정 화면으로 이동", example = "true") boolean needsNickname) {
}
