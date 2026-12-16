package com.muldeum.backend.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;

public record NicknameRequest(
        @NotBlank @Size(min = 2, max = 10)
        @Pattern(regexp = "^\\S(?:.*\\S)$", message = "닉네임 앞뒤 공백을 제거해 주세요.")
        @Schema(description = "중복 불가, 2~10자. 앞뒤 공백 불가", example = "진저") String nickname) {
}
