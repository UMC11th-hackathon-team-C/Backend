package com.muldeum.backend.color.dto;

import jakarta.validation.constraints.NotNull;

// 도감에서 서로 다른 보유 색 2개를 섞어 내일의 색을 만드는 요청 DTO
public record ColorMixRequest(
        @NotNull(message = "첫 번째 재료 색상을 선택해 주세요.") Long firstColorId,

        @NotNull(message = "두 번째 재료 색상을 선택해 주세요.") Long secondColorId) {
}