package com.muldeum.backend.mission.service;

import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import com.muldeum.backend.mission.dto.CollectionDetailResponse;
import com.muldeum.backend.mission.dto.MissionVerifyResponse;
import com.muldeum.backend.mission.dto.MonthlyCollectionResponse;
import com.muldeum.backend.mission.dto.PhotoDeleteResponse;
import com.muldeum.backend.mission.dto.TodayMissionResponse;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

// 프론트엔드 우선 연동을 위한 미션·컬렉션 Mock 서비스 (추후 DB·S3·Rekognition 로직으로 교체)
@Service
public class MissionService {

    public TodayMissionResponse getTodayMission(Long userId) {
        return new TodayMissionResponse(
                101L,
                LocalDate.now(),
                1L,
                "빨강",
                "#FFA8A0",
                false);
    }

    public MissionVerifyResponse verifyTodayPhoto(Long userId, MultipartFile image, boolean mockSuccess) {
        // 빈 파일 업로드 시 400 에러 반환
        if (image == null || image.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }

        MissionVerifyResponse.TargetColor target = new MissionVerifyResponse.TargetColor("빨강", "#FFA8A0");

        if (mockSuccess) {
            return new MissionVerifyResponse(
                    true,
                    target,
                    List.of("#8C7A6B", "#FFA8A0", "#F5EFE6", "#4A5568", "#D6C7B2"),
                    2,
                    94.5,
                    "https://muldeum-bucket.s3.ap-southeast-2.amazonaws.com/missions/" + userId + "/today.jpg");
        }

        // 판정 실패 시 피그마 규칙대로 사진은 저장하지 않고(photoUrl = null) 대표색 5개만 반환
        return new MissionVerifyResponse(
                false,
                target,
                List.of("#7D7D82", "#A8A8AD", "#D1D1D6", "#48484A", "#AEAEB2"),
                null,
                31.2,
                null);
    }

    public MonthlyCollectionResponse getMonthlyCollection(Long userId, int year, int month) {
        if (month < 1 || month > 12) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }

        LocalDate sampleDate1 = LocalDate.of(year, month, 11);
        LocalDate sampleDate2 = LocalDate.of(year, month, 15);

        return new MonthlyCollectionResponse(
                year,
                month,
                List.of(
                        new MonthlyCollectionResponse.CollectionDayItem(
                                95L, sampleDate1, "레드", "#FFA8A0", true, false),
                        new MonthlyCollectionResponse.CollectionDayItem(
                                99L, sampleDate2, "라벤더 퍼플", "#B8A1E3", true, sampleDate2.equals(LocalDate.now()))));
    }

    public CollectionDetailResponse getCollectionDetail(Long userId, Long missionId) {
        if (missionId == null || missionId <= 0) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }

        return new CollectionDetailResponse(
                missionId,
                LocalDate.of(2026, 12, 15),
                "화",
                "라벤더 퍼플",
                "#B8A1E3",
                "https://muldeum-bucket.s3.ap-southeast-2.amazonaws.com/missions/" + userId + "/" + missionId + ".jpg");
    }

    public PhotoDeleteResponse deleteCollectionPhoto(Long userId, Long missionId) {
        if (missionId == null || missionId <= 0) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return new PhotoDeleteResponse(missionId, true);
    }
}