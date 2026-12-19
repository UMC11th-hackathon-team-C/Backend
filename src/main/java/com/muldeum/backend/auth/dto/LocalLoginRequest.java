package com.muldeum.backend.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record LocalLoginRequest(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{4,50}")
        @Schema(description = "가입한 아이디, 대소문자 구분 없음. 기존 계정 호환을 위해 영문·숫자·_·- 4~50자 허용", example = "ginger") String loginId,
        @NotBlank @Pattern(regexp = "[!-~]{8,64}")
        @Schema(description = "비밀번호, 대소문자 구분. ASCII 8~64자, 공백 불가", example = "Example1234!", accessMode = Schema.AccessMode.WRITE_ONLY)
        String password) {
    @Override
    public String toString() {
        return "LocalLoginRequest[REDACTED]";
    }
}
