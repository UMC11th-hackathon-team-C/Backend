package com.muldeum.backend.color.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

// 도감에서 서로 다른 보유 색 2개를 섞어 내일의 색을 만드는 요청 DTO
public record ColorMixRequest(
        @NotNull(message = "첫 번째 재료 색상을 선택해 주세요.") Long firstColorId,

        @NotNull(message = "두 번째 재료 색상을 선택해 주세요.") Long secondColorId,

        @Schema(description = "도감 저장 및 내일의 색 예약 여부 (기본값 true, false면 조합 기회만 차감)", example = "true")
        Boolean saveToCollection) {

    // 생략(null) 시 기존 명세와 동일하게 도감 저장 및 내일의 색 예약을 수행
    public boolean shouldSaveToCollection() {
        return saveToCollection == null || saveToCollection;
    }
}
