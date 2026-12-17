package com.muldeum.backend.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record KakaoLoginRequest(
        @NotBlank @Size(max = 4096)
        @Schema(description = "Flutter 카카오 SDK가 발급한 액세스 토큰", example = "kakao-sdk-access-token")
        String kakaoAccessToken) {
}
