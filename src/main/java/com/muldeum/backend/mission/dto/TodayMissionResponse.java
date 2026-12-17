package com.muldeum.backend.mission.dto;

import java.time.LocalDate;

// 촬영 화면 진입 시 표시할 오늘의 미션 색상 응답 DTO
public record TodayMissionResponse(
        Long missionId,
        LocalDate missionDate,
        Long colorId,
        String colorName,
        String hexCode,
        boolean isVerified) {
}