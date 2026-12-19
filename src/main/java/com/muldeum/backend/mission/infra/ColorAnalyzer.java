package com.muldeum.backend.mission.infra;

// 업로드된 이미지 바이트에서 전체 대표색 및 전경(피사체) 대표색을 추출하는 추상화 인터페이스
public interface ColorAnalyzer {
    ColorAnalysisResult analyze(byte[] imageBytes);
}
