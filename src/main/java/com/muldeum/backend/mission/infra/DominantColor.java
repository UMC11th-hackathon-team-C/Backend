package com.muldeum.backend.mission.infra;

// Rekognition 또는 로컬 이미지 분석기가 반환하는 대표색 1개 정보
public record DominantColor(
        String hexCode,
        int red,
        int green,
        int blue,
        double pixelPercent) {
}
