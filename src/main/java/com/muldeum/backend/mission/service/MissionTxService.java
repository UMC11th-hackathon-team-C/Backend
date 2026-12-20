package com.muldeum.backend.mission.service;

import com.muldeum.backend.color.entity.Color;
import com.muldeum.backend.color.entity.UserColor;
import com.muldeum.backend.color.repository.ColorRepository;
import com.muldeum.backend.color.repository.UserColorRepository;
import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import com.muldeum.backend.mission.entity.DailyMission;
import com.muldeum.backend.mission.entity.MissionSourceType;
import com.muldeum.backend.mission.repository.DailyMissionRepository;
import com.muldeum.backend.user.entity.User;
import com.muldeum.backend.user.repository.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// 외부 API(Rekognition·S3)와 DB 커넥션 점유를 분리하기 위한 짧은 트랜잭션 전담 서비스
@Service
public class MissionTxService {

    private final DailyMissionRepository dailyMissionRepository;
    private final ColorRepository colorRepository;
    private final UserColorRepository userColorRepository;
    private final UserRepository userRepository;

    public MissionTxService(
            DailyMissionRepository dailyMissionRepository,
            ColorRepository colorRepository,
            UserColorRepository userColorRepository,
            UserRepository userRepository) {
        this.dailyMissionRepository = dailyMissionRepository;
        this.colorRepository = colorRepository;
        this.userColorRepository = userColorRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public Optional<DailyMission> findMissionWithColor(Long userId, LocalDate date) {
        return dailyMissionRepository.findByUserIdAndMissionDateWithColor(userId, date);
    }

    // 동시 요청 시 유니크 제약(uk_daily_missions_user_date) 충돌을 안전하게 복구하기 위해 독립 트랜잭션 사용
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public DailyMission createTodayRandomMission(Long userId, LocalDate today) {
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        user.requireActive();
        List<Color> palette = colorRepository.findAllByDefaultPaletteTrueOrderByIdAsc();
        if (palette.isEmpty()) {
            throw new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR);
        }
        Color picked = palette.get(ThreadLocalRandom.current().nextInt(palette.size()));
        DailyMission mission = DailyMission.randomMission(user, picked, today);
        return dailyMissionRepository.saveAndFlush(mission);
    }

    // S3 업로드 이후 짧은 쓰기 트랜잭션에서 비관적 락으로 중복 인증을 최종 차단하고 도감(user_colors) 반영
    @Transactional
    public Long completeVerification(
            Long userId,
            Long missionId,
            String objectKey,
            String extractedHex,
            double similarityScore,
            LocalDateTime verifiedAt) {
        userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED)).requireActive();
        DailyMission mission = dailyMissionRepository.findByIdAndUserIdForUpdate(missionId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));

        if (mission.isVerified()) {
            throw new BusinessException(ErrorCode.MISSION_ALREADY_VERIFIED);
        }

        mission.markVerified(objectKey, extractedHex, similarityScore, verifiedAt);

        Color targetColor = mission.getColor();
        UserColor userColor = userColorRepository.findByUserIdAndColorId(userId, targetColor.getId())
                .map(existing -> {
                    existing.recordVerification(objectKey, verifiedAt);
                    return existing;
                })
                .orElseGet(() -> {
                    UserColor acquired;
                    if (mission.getSourceType() == MissionSourceType.MIXED) {
                        acquired = UserColor.mixed(mission.getUser(), targetColor,
                                mission.getParentColor1(), mission.getParentColor2());
                        acquired.recordVerification(objectKey);
                    } else {
                        acquired = UserColor.verified(mission.getUser(), targetColor, objectKey);
                    }
                    return userColorRepository.save(acquired);
                });

        return userColor.getId();
    }

    @Transactional(readOnly = true)
    public List<DailyMission> findVerifiedMonthlyMissions(Long userId, LocalDate startDate, LocalDate endDate) {
        return dailyMissionRepository.findVerifiedMonthlyMissions(userId, startDate, endDate);
    }

    @Transactional(readOnly = true)
    public CollectionDetailSnapshot findCollectionDetail(Long userId, Long missionId) {
        DailyMission mission = dailyMissionRepository.findByIdAndUserIdWithColor(missionId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (!mission.isVerified()) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        Long userColorId = userColorRepository.findByUserIdAndColorId(userId, mission.getColor().getId())
                .map(UserColor::getId)
                .orElse(null);
        return new CollectionDetailSnapshot(mission, userColorId);
    }

    @Transactional(readOnly = true)
    public String findPhotoKeyForDeletion(Long userId, Long missionId) {
        DailyMission mission = dailyMissionRepository.findByIdAndUserIdWithColor(missionId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (!mission.isVerified() || mission.getPhotoUrl() == null) {
            throw new BusinessException(ErrorCode.PHOTO_NOT_FOUND);
        }
        return mission.getPhotoUrl();
    }

    // S3 삭제 성공 후 DB의 photo_url을 비우고 도감 대표 사진을 최신 남은 사진으로 대체합니다.
    @Transactional
    public String clearPhotoAndReplaceRepresentative(Long userId, Long missionId) {
        userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED)).requireActive();
        DailyMission mission = dailyMissionRepository.findByIdAndUserIdForUpdate(missionId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (!mission.isVerified() || mission.getPhotoUrl() == null) {
            throw new BusinessException(ErrorCode.PHOTO_NOT_FOUND);
        }

        String oldPhotoKey = mission.getPhotoUrl();
        mission.clearPhoto();
        dailyMissionRepository.flush();

        Long colorId = mission.getColor().getId();
        userColorRepository.findByUserIdAndColorId(userId, colorId).ifPresent(userColor -> {
            if (oldPhotoKey.equals(userColor.getRepresentativePhotoUrl())) {
                String replacement = dailyMissionRepository
                        .findFirstByUserIdAndColorIdAndVerifiedTrueAndPhotoUrlIsNotNullOrderByMissionDateDesc(
                                userId, colorId)
                        .map(DailyMission::getPhotoUrl)
                        .orElse(null);
                userColor.updateRepresentativePhotoUrl(replacement);
            }
        });

        return oldPhotoKey;
    }

    public record CollectionDetailSnapshot(DailyMission mission, Long userColorId) {
    }
}
