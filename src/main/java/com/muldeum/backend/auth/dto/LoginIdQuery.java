package com.muldeum.backend.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record LoginIdQuery(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9]{4,20}", message = "아이디는 영문·숫자로 4~20자여야 합니다.")
        @Schema(description = "중복 확인할 아이디, 영문·숫자 4~20자", example = "ginger", requiredMode = Schema.RequiredMode.REQUIRED)
        String loginId) {
}
