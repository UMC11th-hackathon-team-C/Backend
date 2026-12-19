package com.muldeum.backend.mission.infra;

import java.util.List;

// 전체 이미지 대표색과 전경(피사체) 대표색을 함께 전달하는 색상 분석 결과 모델
public record ColorAnalysisResult(
        List<DominantColor> dominantColors,
        List<DominantColor> foregroundColors) {

    public ColorAnalysisResult {
        dominantColors = dominantColors == null ? List.of() : List.copyOf(dominantColors);
        foregroundColors = foregroundColors == null ? List.of() : List.copyOf(foregroundColors);
    }

    public static ColorAnalysisResult empty() {
        return new ColorAnalysisResult(List.of(), List.of());
    }
}
