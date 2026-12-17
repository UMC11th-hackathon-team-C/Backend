package com.muldeum.backend.mission.dto;

// 컬렉션 인증 사진 삭제 결과 응답 DTO (색상 인증 기록은 유지하고 사진만 제거)
public record PhotoDeleteResponse(
        Long missionId,
        boolean deleted) {
}