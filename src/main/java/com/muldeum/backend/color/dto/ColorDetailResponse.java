package com.muldeum.backend.color.dto;

import java.time.LocalDate;

// 도감에서 특정 색 타일 클릭 시 보여주는 상세 정보 및 조합 재료 응답 DTO
public record ColorDetailResponse(
        Long userColorId,
        Long colorId,
        String colorName,
        String hexCode,
        String acquireType,
        LocalDate acquiredDate,
        int verifyCount,
        String representativePhotoUrl,
        ColorSummary parentColor1,
        ColorSummary parentColor2) {
}