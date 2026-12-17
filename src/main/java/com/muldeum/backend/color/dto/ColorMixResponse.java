package com.muldeum.backend.color.dto;

import java.time.LocalDate;

// 색 조합 결과(신규 색상 도감 등록 + 내일 미션 자동 예약 완료) 응답 DTO
public record ColorMixResponse(
        Long userColorId,
        ColorSummary newColor,
        ColorSummary parentColor1,
        ColorSummary parentColor2,
        LocalDate reservedDate,
        int availableMixCount,
        boolean canMixToday) {
}