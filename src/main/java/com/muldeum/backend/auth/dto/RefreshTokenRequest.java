package com.muldeum.backend.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefreshTokenRequest(
        @NotBlank @Size(max = 256)
        @Schema(description = "로그인·가입·갱신 응답의 물듦 refreshToken", example = "1.example-refresh-token") String refreshToken) {
    @Override public String toString() { return "RefreshTokenRequest[REDACTED]"; }
}
