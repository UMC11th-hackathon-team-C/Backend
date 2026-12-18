package com.muldeum.backend.mission.dto;

import java.util.List;

// 사진 색상 판정 결과(성공/실패 공통) 및 추출된 대표색 5개 응답 DTO
public record MissionVerifyResponse(
        boolean isVerified,
        TargetColor targetColor,
        List<String> representativeColors,
        Integer matchedIndex,
        double similarityScore,
        String photoUrl,
        Long userColorId) {
    public record TargetColor(
            String name,
            String hexCode) {
    }
}
