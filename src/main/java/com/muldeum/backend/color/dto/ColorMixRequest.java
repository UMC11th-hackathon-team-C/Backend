package com.muldeum.backend.color.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

// 도감에서 서로 다른 보유 색 2개를 섞어 내일의 색을 만드는 요청 DTO
public record ColorMixRequest(
        @NotNull(message = "첫 번째 재료 색상을 선택해 주세요.") Long firstColorId,

        @NotNull(message = "두 번째 재료 색상을 선택해 주세요.") Long secondColorId,

        @Schema(description = "내일 미션 예약 여부. 도감 등록은 사진 인증 성공 후 수행 (기본값 true, false면 조합 기회만 차감)", example = "true")
        Boolean saveToCollection) {

    // 기존 JSON 필드명은 호환을 위해 유지하며, 생략(null) 시 내일 미션을 예약합니다.
    public boolean shouldReserveForTomorrow() {
        return saveToCollection == null || saveToCollection;
    }
}
