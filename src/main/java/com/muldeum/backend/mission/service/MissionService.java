package com.muldeum.backend.mission.service;

import com.muldeum.backend.color.dto.ColorSummary;
import com.muldeum.backend.color.entity.Color;
import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import com.muldeum.backend.mission.domain.ColorSimilarityMatcher;
import com.muldeum.backend.mission.dto.CollectionDetailResponse;
import com.muldeum.backend.mission.dto.MissionVerifyResponse;
import com.muldeum.backend.mission.dto.MonthlyCollectionResponse;
import com.muldeum.backend.mission.dto.PhotoDeleteResponse;
import com.muldeum.backend.mission.dto.TodayMissionResponse;
import com.muldeum.backend.mission.entity.DailyMission;
import com.muldeum.backend.mission.infra.ColorAnalysisResult;
import com.muldeum.backend.mission.infra.ColorAnalyzer;
import com.muldeum.backend.mission.infra.DominantColor;
import com.muldeum.backend.mission.infra.LocalImageColorAnalyzer;
import com.muldeum.backend.mission.infra.PhotoStorage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

// 외부 API(Rekognition·S3)와 DB 트랜잭션 경계를 분리해 조율하는 미션·컬렉션 퍼사드 서비스
@Service
public class MissionService {

    private static final Logger log = LoggerFactory.getLogger(MissionService.class);
    private static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;
    private static final long MAX_IMAGE_PIXELS = 20_000_000L;
    private static final int DISPLAY_COLOR_LIMIT = 5;

    private final MissionTxService missionTxService;
    private final ColorAnalyzer colorAnalyzer;
    private final LocalImageColorAnalyzer localFallbackAnalyzer;
    private final ColorSimilarityMatcher colorSimilarityMatcher;
    private final PhotoStorage photoStorage;
    private final Clock clock;

    @Autowired
    public MissionService(
            MissionTxService missionTxService,
            ColorAnalyzer colorAnalyzer,
            ColorSimilarityMatcher colorSimilarityMatcher,
            PhotoStorage photoStorage,
            Clock clock,
            @Value("${app.rekognition.max-dominant-colors:10}") int maxDominantColors) {
        this(
                missionTxService,
                colorAnalyzer,
                new LocalImageColorAnalyzer(maxDominantColors),
                colorSimilarityMatcher,
                photoStorage,
                clock);
    }

    public MissionService(
            MissionTxService missionTxService,
            ColorAnalyzer colorAnalyzer,
            LocalImageColorAnalyzer localFallbackAnalyzer,
            ColorSimilarityMatcher colorSimilarityMatcher,
            PhotoStorage photoStorage,
            Clock clock) {
        this.missionTxService = missionTxService;
        this.colorAnalyzer = colorAnalyzer;
        this.localFallbackAnalyzer = localFallbackAnalyzer;
        this.colorSimilarityMatcher = colorSimilarityMatcher;
        this.photoStorage = photoStorage;
        this.clock = clock;
    }

    public TodayMissionResponse getTodayMission(Long userId) {
        LocalDate today = LocalDate.now(clock);
        DailyMission todayMission = getOrCreateTodayMission(userId, today);
        ColorSummary tomorrowColor = missionTxService.findMissionWithColor(userId, today.plusDays(1))
                .map(m -> toColorSummary(m.getColor()))
                .orElse(null);

        Color color = todayMission.getColor();
        return new TodayMissionResponse(
                todayMission.getId(),
                todayMission.getMissionDate(),
                color.getId(),
                color.getName(),
                color.getHexCode(),
                todayMission.isVerified(),
                todayMission.getSourceType().name(),
                tomorrowColor);
    }

    public MissionVerifyResponse verifyTodayPhoto(Long userId, MultipartFile image) {
        ValidatedImage validatedImage = validateAndReadImage(image);
        LocalDate today = LocalDate.now(clock);

        // 1) 짧은 읽기/생성 트랜잭션으로 오늘 미션 확인 및 이미 인증된 경우 외부 API 호출 전 즉시 차단
        DailyMission todayMission = getOrCreateTodayMission(userId, today);
        if (todayMission.isVerified()) {
            throw new BusinessException(ErrorCode.MISSION_ALREADY_VERIFIED);
        }

        Color targetColor = todayMission.getColor();
        MissionVerifyResponse.TargetColor targetDto = new MissionVerifyResponse.TargetColor(
                targetColor.getName(),
                targetColor.getHexCode());

        // 2) 트랜잭션 밖에서 Rekognition(Bytes) 또는 로컬 분석기로 전체·전경 대표색 추출
        ColorAnalysisResult analysis = colorAnalyzer.analyze(validatedImage.bytes());

        // 3) 현실 사물 기준 HSV 범위 및 최소 픽셀 비율 합산 판정 (전체 OR 전경)
        ColorSimilarityMatcher.MatchResult match = colorSimilarityMatcher.evaluate(
                targetColor.getHexCode(), analysis);

        // AWS 팔레트 양자화로 오인·실패할 수 있으므로, 실패 시 원본 픽셀 기반 로컬 분석으로 1회 재검증
        if (!match.verified() && shouldRunLocalFallback()) {
            ColorAnalysisResult fallbackAnalysis = localFallbackAnalyzer.analyze(validatedImage.bytes());
            ColorSimilarityMatcher.MatchResult fallbackMatch = colorSimilarityMatcher.evaluate(
                    targetColor.getHexCode(), fallbackAnalysis);
            if (fallbackMatch.verified()) {
                log.info("AWS 색상 판정 실패 후 로컬 픽셀 재검증으로 통과했습니다. missionId={}, targetHex={}, matchedHex={}",
                        todayMission.getId(), targetColor.getHexCode(), fallbackMatch.matchedHexCode());
                analysis = fallbackAnalysis;
                match = fallbackMatch;
            }
        }

        // 프론트 응답은 기존 계약대로 최대 5개 대표색 유지 (6~10위·전경 매칭 시 마지막 슬롯에 배치)
        DisplayedColors displayed = buildDisplayedColors(analysis.dominantColors(), match);

        if (!match.verified()) {
            return new MissionVerifyResponse(
                    false,
                    targetDto,
                    displayed.representativeColors(),
                    null,
                    match.similarityScore(),
                    null,
                    null);
        }

        // 4) 인증 성공 시에만 S3 업로드 수행 (표준 MIME 타입으로 정규화)
        String uploadedKey = photoStorage.uploadMissionPhoto(
                userId,
                todayMission.getId(),
                validatedImage.bytes(),
                validatedImage.normalizedContentType());

        // 5) 짧은 쓰기 트랜잭션 커밋 (동시 요청 충돌이나 DB 오류 시 방금 올린 S3 파일 보상 삭제)
        Long userColorId;
        try {
            userColorId = missionTxService.completeVerification(
                    userId,
                    todayMission.getId(),
                    uploadedKey,
                    match.matchedHexCode(),
                    match.similarityScore(),
                    LocalDateTime.now(clock));
        } catch (RuntimeException e) {
            safeDeletePhoto(uploadedKey);
            throw e;
        }

        String resolvedUrl = photoStorage.resolvePhotoUrl(uploadedKey);
        return new MissionVerifyResponse(
                true,
                targetDto,
                displayed.representativeColors(),
                displayed.matchedIndex(),
                match.similarityScore(),
                resolvedUrl,
                userColorId);
    }

    public MonthlyCollectionResponse getMonthlyCollection(Long userId, int year, int month) {
        if (year < 1 || year > 9999 || month < 1 || month > 12) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }

        YearMonth yearMonth = YearMonth.of(year, month);
        LocalDate today = LocalDate.now(clock);
        List<DailyMission> missions = missionTxService.findVerifiedMonthlyMissions(
                userId, yearMonth.atDay(1), yearMonth.atEndOfMonth());

        List<MonthlyCollectionResponse.CollectionDayItem> days = missions.stream()
                .map(mission -> new MonthlyCollectionResponse.CollectionDayItem(
                        mission.getId(),
                        mission.getMissionDate(),
                        mission.getColor().getName(),
                        mission.getColor().getHexCode(),
                        mission.getPhotoUrl() != null && !mission.getPhotoUrl().isBlank(),
                        mission.getMissionDate().equals(today),
                        mission.isVerified(),
                        mission.getSourceType().name()))
                .toList();

        return new MonthlyCollectionResponse(year, month, days);
    }

    public CollectionDetailResponse getCollectionDetail(Long userId, Long missionId) {
        if (missionId == null || missionId <= 0) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }

        MissionTxService.CollectionDetailSnapshot snapshot = missionTxService.findCollectionDetail(userId, missionId);
        DailyMission mission = snapshot.mission();
        String resolvedUrl = photoStorage.resolvePhotoUrl(mission.getPhotoUrl());

        return new CollectionDetailResponse(
                mission.getId(),
                mission.getMissionDate(),
                toKoreanDayOfWeek(mission.getMissionDate().getDayOfWeek()),
                mission.getColor().getName(),
                mission.getColor().getHexCode(),
                resolvedUrl,
                resolvedUrl != null,
                mission.getSourceType().name(),
                snapshot.userColorId());
    }

    public PhotoDeleteResponse deleteCollectionPhoto(Long userId, Long missionId) {
        if (missionId == null || missionId <= 0) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }

        String oldPhotoKey = missionTxService.findPhotoKeyForDeletion(userId, missionId);
        // S3 실패는 503으로 전파하고 DB 경로를 보존합니다. 외부 호출 중에는 DB 트랜잭션을 열지 않습니다.
        photoStorage.deletePhoto(oldPhotoKey);
        // S3 삭제 확인 후에만 DB를 정리합니다. DB 실패 시에도 경로가 남아 동일 삭제를 재시도할 수 있습니다.
        missionTxService.clearPhotoAndReplaceRepresentative(userId, missionId);
        return new PhotoDeleteResponse(missionId, true);
    }

    private DailyMission getOrCreateTodayMission(Long userId, LocalDate today) {
        return missionTxService.findMissionWithColor(userId, today)
                .orElseGet(() -> {
                    try {
                        return missionTxService.createTodayRandomMission(userId, today);
                    } catch (DataIntegrityViolationException e) {
                        // 동시 진입으로 다른 요청이 먼저 생성한 경우 기존 오늘 미션을 재조회해 반환
                        return missionTxService.findMissionWithColor(userId, today)
                                .orElseThrow(() -> e);
                    }
                });
    }

    private ValidatedImage validateAndReadImage(MultipartFile image) {
        if (image == null || image.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
        if (image.getSize() > MAX_IMAGE_BYTES) {
            throw new MaxUploadSizeExceededException(MAX_IMAGE_BYTES);
        }
        // 모바일 클라이언트가 보내는 'image/jpg'나 '; charset=...' 파라미터를 정규화
        String rawType = image.getContentType();
        String baseType = rawType == null ? "" : rawType.split(";")[0].trim().toLowerCase();
        boolean png = "image/png".equals(baseType);
        boolean jpeg = "image/jpeg".equals(baseType) || "image/jpg".equals(baseType);
        if (!png && !jpeg) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }

        try {
            byte[] bytes = image.getBytes();
            if (bytes.length == 0) {
                throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
            }
            if (bytes.length > MAX_IMAGE_BYTES) {
                throw new MaxUploadSizeExceededException(MAX_IMAGE_BYTES);
            }
            BufferedImage decodedImage;
            try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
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
                    // 압축 폭탄 이미지의 메모리 과다 사용을 디코딩 전에 차단
                    long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                    if (pixels <= 0 || pixels > MAX_IMAGE_PIXELS) {
                        throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
                    }
                    decodedImage = reader.read(0);
                    if (decodedImage == null) {
                        throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
                    }
                } finally {
                    reader.dispose();
                }
            }
            if (png && decodedImage.getColorModel().hasAlpha()) {
                bytes = flattenPngOnWhite(decodedImage);
            }
            String normalizedContentType = png ? "image/png" : "image/jpeg";
            return new ValidatedImage(bytes, normalizedContentType);
        } catch (IOException | IllegalArgumentException e) {
            // ImageIO가 출력 용량 초과를 IOException으로 감싼 경우에도 413을 유지합니다.
            for (Throwable cause = e; cause != null; cause = cause.getCause()) {
                if (cause instanceof MaxUploadSizeExceededException tooLarge) {
                    throw tooLarge;
                }
            }
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
    }

    // AWS·로컬 판정·S3에 모두 동일한 불투명 PNG를 전달합니다.
    private byte[] flattenPngOnWhite(BufferedImage image) throws IOException {
        BufferedImage opaque = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        var graphics = opaque.createGraphics();
        try {
            graphics.setColor(java.awt.Color.WHITE);
            graphics.fillRect(0, 0, opaque.getWidth(), opaque.getHeight());
            graphics.drawImage(image, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        try (var output = new LimitedImageBuffer()) {
            if (!ImageIO.write(opaque, "png", output)) {
                throw new IOException("PNG encoder unavailable");
            }
            return output.toByteArray();
        }
    }

    private static final class LimitedImageBuffer extends ByteArrayOutputStream {
        @Override
        public synchronized void write(int value) {
            checkSize(1);
            super.write(value);
        }

        @Override
        public synchronized void write(byte[] bytes, int offset, int length) {
            checkSize(length);
            super.write(bytes, offset, length);
        }

        private void checkSize(int additionalBytes) {
            if ((long) count + additionalBytes > MAX_IMAGE_BYTES) {
                throw new MaxUploadSizeExceededException(MAX_IMAGE_BYTES);
            }
        }
    }

    private DisplayedColors buildDisplayedColors(
            List<DominantColor> dominantColors,
            ColorSimilarityMatcher.MatchResult match) {
        List<String> topColors = new ArrayList<>();
        if (dominantColors != null) {
            dominantColors.stream()
                    .limit(DISPLAY_COLOR_LIMIT)
                    .map(DominantColor::hexCode)
                    .forEach(topColors::add);
        }

        if (!match.verified()) {
            return new DisplayedColors(List.copyOf(topColors), null);
        }

        // 전체 대표색 상위 5개 안에서 이미 매칭된 경우 그대로 유지
        Integer idx = match.matchedIndex();
        if (!match.matchedFromForeground() && idx != null && idx >= 1 && idx <= topColors.size()) {
            return new DisplayedColors(List.copyOf(topColors), idx);
        }

        // 6~10위 또는 전경(Foreground)에서만 매칭된 경우: 상위 5개 내 동일 HEX가 있으면 재사용, 없으면 마지막 슬롯에 배치
        String matchedHex = match.matchedHexCode();
        if (matchedHex == null || matchedHex.isBlank()) {
            return new DisplayedColors(List.copyOf(topColors), topColors.isEmpty() ? null : 1);
        }

        for (int i = 0; i < topColors.size(); i++) {
            if (matchedHex.equalsIgnoreCase(topColors.get(i))) {
                return new DisplayedColors(List.copyOf(topColors), i + 1);
            }
        }

        if (topColors.size() >= DISPLAY_COLOR_LIMIT) {
            topColors.set(DISPLAY_COLOR_LIMIT - 1, matchedHex);
            return new DisplayedColors(List.copyOf(topColors), DISPLAY_COLOR_LIMIT);
        }

        topColors.add(matchedHex);
        return new DisplayedColors(List.copyOf(topColors), topColors.size());
    }

    private record DisplayedColors(List<String> representativeColors, Integer matchedIndex) {
    }

    private record ValidatedImage(byte[] bytes, String normalizedContentType) {
    }

    private boolean shouldRunLocalFallback() {
        return localFallbackAnalyzer != null && !(colorAnalyzer instanceof LocalImageColorAnalyzer);
    }

    private void safeDeletePhoto(String objectKey) {
        try {
            photoStorage.deletePhoto(objectKey);
        } catch (RuntimeException e) {
            log.warn("S3 사진 삭제 중 오류가 발생했습니다. key={}", objectKey, e);
        }
    }

    private ColorSummary toColorSummary(Color color) {
        return new ColorSummary(color.getId(), color.getName(), color.getHexCode());
    }

    private String toKoreanDayOfWeek(DayOfWeek dayOfWeek) {
        return switch (dayOfWeek) {
            case MONDAY -> "월";
            case TUESDAY -> "화";
            case WEDNESDAY -> "수";
            case THURSDAY -> "목";
            case FRIDAY -> "금";
            case SATURDAY -> "토";
            case SUNDAY -> "일";
        };
    }
}
