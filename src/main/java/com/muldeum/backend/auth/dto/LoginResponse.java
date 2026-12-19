package com.muldeum.backend.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record LoginResponse(
        @Schema(description = "물듦 서비스 액세스 토큰") String accessToken,
        @Schema(example = "Bearer") String tokenType,
        @Schema(description = "유효 시간, 초 단위", example = "3600") long expiresIn,
        @Schema(description = "true이면 닉네임 설정 화면으로 이동", example = "true") boolean needsNickname,
        @Schema(description = "물듦 리프레시 토큰. API 인증 헤더에 사용하지 않음") String refreshToken,
        @Schema(description = "리프레시 토큰 유효 시간(초). 교체 시 다시 계산", example = "1209600") long refreshExpiresIn) {
    @Override public String toString() { return "LoginResponse[REDACTED]"; }
}
