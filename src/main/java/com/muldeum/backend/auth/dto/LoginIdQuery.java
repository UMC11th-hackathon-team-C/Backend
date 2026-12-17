package com.muldeum.backend.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record LoginIdQuery(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{4,50}")
        @Schema(description = "중복 확인할 아이디, 영문·숫자·_·- 4~50자", example = "ginger", requiredMode = Schema.RequiredMode.REQUIRED)
        String loginId) {
}
