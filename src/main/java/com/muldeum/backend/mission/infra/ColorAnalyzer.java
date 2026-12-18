package com.muldeum.backend.mission.infra;

import java.util.List;

// 업로드된 이미지 바이트에서 대표색 목록(최대 5개)을 추출하는 추상화 인터페이스
public interface ColorAnalyzer {
    List<DominantColor> extractDominantColors(byte[] imageBytes);
}
