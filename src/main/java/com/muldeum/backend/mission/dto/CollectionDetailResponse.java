package com.muldeum.backend.mission.dto;

import java.time.LocalDate;

// 컬렉션 달력에서 특정 날짜 클릭 시 띄우는 인증 사진 상세 팝업 DTO
public record CollectionDetailResponse(
        Long missionId,
        LocalDate date,
        String dayOfWeek,
        String colorName,
        String hexCode,
        String photoUrl,
        boolean hasPhoto,
        String sourceType,
        Long userColorId) {
}
