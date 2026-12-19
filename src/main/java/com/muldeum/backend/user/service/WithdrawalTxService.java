package com.muldeum.backend.user.service;

import com.muldeum.backend.auth.service.KakaoClient;
import com.muldeum.backend.color.repository.UserColorRepository;
import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import com.muldeum.backend.mission.repository.DailyMissionRepository;
import com.muldeum.backend.user.entity.LoginType;
import com.muldeum.backend.user.repository.UserRepository;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WithdrawalTxService {
    private final UserRepository users;
    private final DailyMissionRepository missions;
    private final UserColorRepository colors;
    private final KakaoClient kakao;

    public WithdrawalTxService(UserRepository users, DailyMissionRepository missions,
                               UserColorRepository colors, KakaoClient kakao) {
        this.users = users;
        this.missions = missions;
        this.colors = colors;
        this.kakao = kakao;
    }

    @Transactional
    public Snapshot begin(Long userId) {
        var user = users.findByIdForUpdate(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        if (user.getLoginType() == LoginType.KAKAO) {
            // 설정 누락은 데이터 삭제·계정 차단 전에 확인. 외부 통신은 하지 않음.
            kakao.requireUnlinkConfigured();
        }
        Set<String> keys = new LinkedHashSet<>(missions.findPhotoKeysByUserId(userId));
        keys.addAll(colors.findPhotoKeysByUserId(userId));
        user.requestWithdrawal();
        return new Snapshot(userId, user.getKakaoId(), Set.copyOf(keys));
    }

    @Transactional
    public void complete(Long userId) {
        var user = users.findByIdForUpdate(userId).orElse(null);
        if (user == null) { return; }
        if (!user.isWithdrawalRequested()) {
            throw new IllegalStateException("Withdrawal not requested");
        }
        // 부모/공유 색상 테이블은 보존하고 회원 종속 데이터만 삭제.
        missions.deleteAllForWithdrawal(userId);
        colors.deleteAllForWithdrawal(userId);
        users.delete(user);
        users.flush();
    }

    @Transactional(readOnly = true)
    public List<Long> pendingIds() {
        return users.findByWithdrawalRequestedTrueOrderByIdAsc().stream()
                .map(user -> user.getId()).toList();
    }

    public record Snapshot(Long userId, String kakaoId, Set<String> photoKeys) { }
}
