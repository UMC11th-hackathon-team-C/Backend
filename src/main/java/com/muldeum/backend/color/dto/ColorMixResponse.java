package com.muldeum.backend.color.dto;

import java.time.LocalDate;
import io.swagger.v3.oas.annotations.media.Schema;

// 색 조합 결과 및 내일 미션 예약 응답. 도감은 사진 인증 성공 시 등록합니다.
public record ColorMixResponse(
        @Schema(description = "조합 시에는 항상 null. 사진 인증 성공 응답의 userColorId를 사용합니다.", nullable = true)
        Long userColorId,
        ColorSummary newColor,
        ColorSummary parentColor1,
        ColorSummary parentColor2,
        LocalDate reservedDate,
        int availableMixCount,
        boolean canMixToday) {
}