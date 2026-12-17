package com.muldeum.backend.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record ProfileResponse(
        @Schema(example = "1") Long userId,
        @Schema(description = "설정 전에는 null", example = "진저", nullable = true) String nickname,
        @Schema(description = "한국 날짜 기준 성공 인증 일수", example = "0") long verifiedDayCount,
        @Schema(description = "도감의 중복 제외 색 개수", example = "0") long colorCount,
        @Schema(description = "true이면 자동 로그인 후에도 닉네임 설정 화면으로 이동") boolean needsNickname) {
}
