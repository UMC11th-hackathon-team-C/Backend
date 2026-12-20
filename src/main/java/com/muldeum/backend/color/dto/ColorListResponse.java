package com.muldeum.backend.color.dto;

import java.util.List;

// 컬러 도감 메인 화면(보유 색 목록 + 7일 인증당 1회 조합 게이지 + 내일 예약 색) 응답 DTO
public record ColorListResponse(
        int collectedCount,
        int progressCount,
        int requiredCount,
        int remainingToNextMix,
        int availableMixCount,
        boolean canMixToday,
        ColorSummary tomorrowColor,
        List<CollectedColorItem> colors) {
    public record CollectedColorItem(
            Long userColorId,
            Long colorId,
            String name,
            String hexCode,
            String acquireType,
            boolean canUseForMix) {
    }
}