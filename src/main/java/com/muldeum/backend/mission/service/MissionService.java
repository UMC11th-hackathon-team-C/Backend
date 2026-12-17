package com.muldeum.backend.mission.service;

import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import com.muldeum.backend.mission.dto.CollectionDetailResponse;
import com.muldeum.backend.mission.dto.MissionVerifyResponse;
import com.muldeum.backend.mission.dto.MonthlyCollectionResponse;
import com.muldeum.backend.mission.dto.PhotoDeleteResponse;
import com.muldeum.backend.mission.dto.TodayMissionResponse;
import java.time.LocalDate;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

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
        validateImage(image);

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

        // Mock 판정만 제공하며 S3 저장·Rekognition 분석은 아직 수행하지 않습니다.
        return new MissionVerifyResponse(
                false,
                target,
                List.of("#7D7D82", "#A8A8AD", "#D1D1D6", "#48484A", "#AEAEB2"),
                null,
                31.2,
                null);
    }

    private void validateImage(MultipartFile image) {
        if (image == null || image.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
        if (image.getSize() > 10L * 1024 * 1024) {
            throw new MaxUploadSizeExceededException(10L * 1024 * 1024);
        }
        boolean png = "image/png".equalsIgnoreCase(image.getContentType());
        boolean jpeg = "image/jpeg".equalsIgnoreCase(image.getContentType());
        if (!png && !jpeg) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(image.getBytes()))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
            }
            var reader = readers.next();
            try {
                String expected = png ? "png" : "JPEG";
                if (!expected.equalsIgnoreCase(reader.getFormatName())) {
                    throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
                }
                reader.setInput(input, true, true);
                // 압축된 파일의 과도한 메모리 사용을 디코딩 전에 제한합니다.
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels <= 0 || pixels > 20_000_000 || reader.read(0) == null) {
                    throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
    }

    public MonthlyCollectionResponse getMonthlyCollection(Long userId, int year, int month) {
        if (year < 1 || year > 9999 || month < 1 || month > 12) {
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
