package com.muldeum.backend.mission.dto;

import java.time.LocalDate;
import java.util.List;

// 컬렉션 탭 월간 인증 달력 조회 응답 DTO
public record MonthlyCollectionResponse(
        int year,
        int month,
        List<CollectionDayItem> days) {
    public record CollectionDayItem(
            Long missionId,
            LocalDate date,
            String colorName,
            String hexCode,
            boolean hasPhoto,
            boolean isToday,
            boolean isVerified,
            String sourceType) {
    }
}
