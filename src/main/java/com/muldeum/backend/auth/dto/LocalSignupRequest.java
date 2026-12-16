package com.muldeum.backend.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LocalSignupRequest(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{4,50}", message = "아이디는 영문·숫자·_·-로 4~50자여야 합니다.")
        @Schema(description = "4~50자, 영문·숫자·_·-. 대소문자를 구분하지 않음", example = "ginger") String loginId,
        @NotBlank @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*[0-9])[!-~]{8,64}$", message = "비밀번호는 영문·숫자를 포함한 공백 없는 ASCII 문자 8~64자여야 합니다.")
        @Schema(description = "8~64자, 영문·숫자 각각 포함. ASCII 특수문자 허용, 공백 불가", example = "Example1234!", accessMode = Schema.AccessMode.WRITE_ONLY)
        String password,
        @NotBlank @Size(min = 2, max = 10) @Pattern(regexp = "^\\S(?:.*\\S)$")
        @Schema(description = "2~10자, 앞뒤 공백 불가, 중복 불가", example = "진저") String nickname) {
    @Override
    public String toString() {
        return "LocalSignupRequest[REDACTED]";
    }
}
