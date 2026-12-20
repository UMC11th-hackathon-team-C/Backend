package com.muldeum.backend.color.service;

import com.muldeum.backend.color.domain.ColorMixRecipe;
import com.muldeum.backend.color.dto.ColorDetailResponse;
import com.muldeum.backend.color.dto.ColorListResponse;
import com.muldeum.backend.color.dto.ColorMixRequest;
import com.muldeum.backend.color.dto.ColorMixResponse;
import com.muldeum.backend.color.dto.ColorSummary;
import com.muldeum.backend.color.entity.Color;
import com.muldeum.backend.color.entity.UserColor;
import com.muldeum.backend.color.repository.ColorRepository;
import com.muldeum.backend.color.repository.UserColorRepository;
import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import com.muldeum.backend.mission.entity.DailyMission;
import com.muldeum.backend.mission.infra.PhotoStorage;
import com.muldeum.backend.mission.repository.DailyMissionRepository;
import com.muldeum.backend.user.entity.User;
import com.muldeum.backend.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 보유 컬러 도감 조회, 조합 게이지 계산, 색 조합 및 내일의 색 예약을 처리하는 서비스
@Service
public class ColorService {

    private static final int VERIFIED_DAYS_PER_MIX_CHANCE = 7;

    private final UserRepository userRepository;
    private final ColorRepository colorRepository;
    private final UserColorRepository userColorRepository;
    private final DailyMissionRepository dailyMissionRepository;
    private final ColorMixRecipe colorMixRecipe;
    private final PhotoStorage photoStorage;
    private final Clock clock;

    public ColorService(
            UserRepository userRepository,
            ColorRepository colorRepository,
            UserColorRepository userColorRepository,
            DailyMissionRepository dailyMissionRepository,
            ColorMixRecipe colorMixRecipe,
            PhotoStorage photoStorage,
            Clock clock) {
        this.userRepository = userRepository;
        this.colorRepository = colorRepository;
        this.userColorRepository = userColorRepository;
        this.dailyMissionRepository = dailyMissionRepository;
        this.colorMixRecipe = colorMixRecipe;
        this.photoStorage = photoStorage;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public ColorListResponse getMyColors(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        user.requireActive();
        LocalDate today = LocalDate.now(clock);

        List<UserColor> userColors = userColorRepository.findAllByUserIdWithColor(userId);
        int collectedCount = userColors.size();
        // 조합권은 도감 색 종류 수가 아닌 누적 사진 인증 일수(조합 예약 미션 인증 포함) 기준으로 7일당 1회 지급
        int verifiedDayCount = Math.toIntExact(dailyMissionRepository.countByUserIdAndVerifiedTrue(userId));
        int progressCount = verifiedDayCount % VERIFIED_DAYS_PER_MIX_CHANCE;
        int remainingToNextMix = VERIFIED_DAYS_PER_MIX_CHANCE - progressCount;
        int availableMixCount = calculateAvailableMixCount(verifiedDayCount, user.getMixCountUsed());
        long mixableColorCount = userColors.stream()
                .filter(uc -> uc.getVerifyCount() > 0)
                .count();
        boolean canMixToday = availableMixCount > 0
                && mixableColorCount >= 2
                && !today.equals(user.getLastMixedDate());

        ColorSummary tomorrowColor = dailyMissionRepository
                .findByUserIdAndMissionDateWithColor(userId, today.plusDays(1))
                .map(mission -> toColorSummary(mission.getColor()))
                .orElse(null);

        List<ColorListResponse.CollectedColorItem> items = userColors.stream()
                .map(uc -> new ColorListResponse.CollectedColorItem(
                        uc.getId(),
                        uc.getColor().getId(),
                        uc.getColor().getName(),
                        uc.getColor().getHexCode(),
                        uc.getAcquireType().name(),
                        uc.getVerifyCount() > 0))
                .toList();

        return new ColorListResponse(
                collectedCount,
                progressCount,
                VERIFIED_DAYS_PER_MIX_CHANCE,
                remainingToNextMix,
                availableMixCount,
                canMixToday,
                tomorrowColor,
                items);
    }

    @Transactional(readOnly = true)
    public ColorDetailResponse getColorDetail(Long userId, Long userColorId) {
        if (userColorId == null || userColorId <= 0) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }

        UserColor uc = userColorRepository.findDetailByIdAndUserId(userColorId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));

        String resolvedPhotoUrl = photoStorage.resolvePhotoUrl(uc.getRepresentativePhotoUrl());
        return new ColorDetailResponse(
                uc.getId(),
                uc.getColor().getId(),
                uc.getColor().getName(),
                uc.getColor().getHexCode(),
                uc.getAcquireType().name(),
                uc.getAcquiredAt().toLocalDate(),
                uc.getVerifyCount(),
                resolvedPhotoUrl,
                uc.getParentColor1() != null ? toColorSummary(uc.getParentColor1()) : null,
                uc.getParentColor2() != null ? toColorSummary(uc.getParentColor2()) : null);
    }

    // 조합 연출 중 결과 색상을 먼저 보여주기 위한 읽기 전용 미리보기 (기회 차감 없음)
    @Transactional(readOnly = true)
    public ColorSummary previewMix(Long userId, Long firstColorId, Long secondColorId) {
        if (firstColorId == null || secondColorId == null || firstColorId.equals(secondColorId)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }

        List<UserColor> owned = userColorRepository.findAllByUserIdWithColor(userId);
        Map<Long, Color> ownedMap = owned.stream()
                .filter(uc -> uc.getVerifyCount() > 0)
                .map(UserColor::getColor)
                .collect(Collectors.toMap(Color::getId, Function.identity(), (a, b) -> a));

        Color first = ownedMap.get(firstColorId);
        Color second = ownedMap.get(secondColorId);
        if (first == null || second == null) {
            throw new BusinessException(ErrorCode.COLOR_NOT_OWNED);
        }

        List<Color> allPalette = colorRepository.findAllByDefaultPaletteTrueOrderByIdAsc();
        Color result = colorMixRecipe.resolveResultColor(first, second, allPalette, ownedMap.keySet());
        return toColorSummary(result);
    }

    @Transactional
    public ColorMixResponse mixColors(Long userId, ColorMixRequest request) {
        if (request.firstColorId().equals(request.secondColorId())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }

        // 동시 요청으로 하루 1회 제한이나 조합 기회를 초과하지 않도록 비관적 쓰기 락 적용
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        user.requireActive();
        LocalDate today = LocalDate.now(clock);

        List<UserColor> owned = userColorRepository.findAllByUserIdWithColor(userId);
        Map<Long, UserColor> ownedByColorId = owned.stream()
                .collect(Collectors.toMap(uc -> uc.getColor().getId(), Function.identity(), (a, b) -> a));

        UserColor firstOwned = ownedByColorId.get(request.firstColorId());
        UserColor secondOwned = ownedByColorId.get(request.secondColorId());
        if (firstOwned == null || secondOwned == null
                || firstOwned.getVerifyCount() <= 0 || secondOwned.getVerifyCount() <= 0) {
            throw new BusinessException(ErrorCode.COLOR_NOT_OWNED);
        }

        int verifiedDayCount = Math.toIntExact(dailyMissionRepository.countByUserIdAndVerifiedTrue(userId));
        int availableMixCount = calculateAvailableMixCount(verifiedDayCount, user.getMixCountUsed());
        if (availableMixCount <= 0) {
            throw new BusinessException(ErrorCode.MIX_CHANCE_EXHAUSTED);
        }
        if (today.equals(user.getLastMixedDate())) {
            throw new BusinessException(ErrorCode.MIX_DAILY_LIMIT_EXCEEDED);
        }

        Color parent1 = firstOwned.getColor();
        Color parent2 = secondOwned.getColor();
        List<Color> allPalette = colorRepository.findAllByDefaultPaletteTrueOrderByIdAsc();
        Set<Long> ownedColorIds = ownedByColorId.keySet();
        Color newColor = colorMixRecipe.resolveResultColor(parent1, parent2, allPalette, ownedColorIds);

        // 저장하지 않더라도 무한 리롤을 막기 위해 조합 기회와 일일 사용 기록은 항상 차감
        user.useMixChance(today);

        LocalDate reservedDate = null;

        if (request.shouldReserveForTomorrow()) {
            // 도감 등록은 예약일의 사진 인증에 성공했을 때만 수행합니다.
            reservedDate = today.plusDays(1);
            DailyMission tomorrowMission = dailyMissionRepository
                    .findByUserIdAndMissionDateWithColor(userId, reservedDate)
                    .orElse(null);
            if (tomorrowMission == null) {
                dailyMissionRepository.save(DailyMission.mixedMission(user, newColor, reservedDate, parent1, parent2));
            } else {
                tomorrowMission.updateReservedColor(newColor, parent1, parent2);
            }
        }

        int remainingAvailableMix = calculateAvailableMixCount(verifiedDayCount, user.getMixCountUsed());
        return new ColorMixResponse(
                null,
                toColorSummary(newColor),
                toColorSummary(parent1),
                toColorSummary(parent2),
                reservedDate,
                remainingAvailableMix,
                false);
    }

    private int calculateAvailableMixCount(int verifiedDayCount, int mixCountUsed) {
        return Math.max(0, (verifiedDayCount / VERIFIED_DAYS_PER_MIX_CHANCE) - mixCountUsed);
    }

    private ColorSummary toColorSummary(Color color) {
        return new ColorSummary(color.getId(), color.getName(), color.getHexCode());
    }
}
