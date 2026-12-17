package com.muldeum.backend.color.service;

import com.muldeum.backend.color.dto.ColorDetailResponse;
import com.muldeum.backend.color.dto.ColorListResponse;
import com.muldeum.backend.color.dto.ColorMixRequest;
import com.muldeum.backend.color.dto.ColorMixResponse;
import com.muldeum.backend.color.dto.ColorSummary;
import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

// 프론트엔드 우선 연동을 위한 컬러 도감·색 조합 Mock 서비스
@Service
public class ColorService {

    public ColorListResponse getMyColors(Long userId) {
        // 피그마 예시 수치: 보유 12개 -> 5 / 7 진행(다음 기회까지 2개 남음), 사용 가능 기회 1회
        return new ColorListResponse(
                12,
                5,
                7,
                2,
                1,
                true,
                null,
                List.of(
                        new ColorListResponse.CollectedColorItem(1L, 1L, "레드", "#FFA8A0", "VERIFIED"),
                        new ColorListResponse.CollectedColorItem(2L, 2L, "살구", "#FFC48A", "VERIFIED"),
                        new ColorListResponse.CollectedColorItem(3L, 3L, "레몬", "#FFE680", "VERIFIED"),
                        new ColorListResponse.CollectedColorItem(4L, 5L, "하늘", "#9EDCF2", "VERIFIED"),
                        new ColorListResponse.CollectedColorItem(5L, 6L, "블루", "#A9B9FF", "VERIFIED"),
                        new ColorListResponse.CollectedColorItem(6L, 7L, "라벤더 퍼플", "#B8A1E3", "MIXED")));
    }

    public ColorDetailResponse getColorDetail(Long userId, Long userColorId) {
        if (userColorId == null || userColorId <= 0) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }

        return new ColorDetailResponse(
                userColorId,
                7L,
                "라벤더 퍼플",
                "#B8A1E3",
                "MIXED",
                LocalDate.of(2026, 12, 15),
                3,
                "https://muldeum-bucket.s3.ap-southeast-2.amazonaws.com/missions/" + userId + "/99.jpg",
                new ColorSummary(1L, "레드", "#FFA8A0"),
                new ColorSummary(6L, "블루", "#A9B9FF"));
    }

    public ColorMixResponse mixColors(Long userId, ColorMixRequest request) {
        // 피그마 규칙: 서로 다른 두 색만 조합 가능
        if (request.firstColorId().equals(request.secondColorId())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }

        return new ColorMixResponse(
                13L,
                new ColorSummary(4L, "민트", "#9FE3B4"),
                new ColorSummary(request.firstColorId(), "레드", "#FFA8A0"),
                new ColorSummary(request.secondColorId(), "하늘", "#9EDCF2"),
                LocalDate.now().plusDays(1),
                0,
                false);
    }
}