package com.muldeum.backend.user.service;

import com.muldeum.backend.color.repository.UserColorRepository;
import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import com.muldeum.backend.mission.repository.DailyMissionRepository;
import com.muldeum.backend.user.dto.ProfileResponse;
import com.muldeum.backend.user.entity.User;
import com.muldeum.backend.user.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {
    private final UserRepository users;
    private final DailyMissionRepository missions;
    private final UserColorRepository colors;

    public UserService(UserRepository users, DailyMissionRepository missions, UserColorRepository colors) {
        this.users = users;
        this.missions = missions;
        this.colors = colors;
    }

    @Transactional(readOnly = true)
    public ProfileResponse profile(Long id) {
        return response(find(id));
    }

    @Transactional(readOnly = true)
    public boolean nicknameAvailable(String nickname) {
        return !users.existsByNickname(nickname);
    }

    @Transactional
    public ProfileResponse setNickname(Long id, String nickname) {
        User user = users.findForNicknameUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        user.requireActive();
        // 네트워크 재시도는 같은 결과를 반환합니다.
        if (nickname.equals(user.getNickname())) {
            return response(user);
        }
        if (user.getNickname() != null) {
            throw new BusinessException(ErrorCode.NICKNAME_ALREADY_SET);
        }
        if (users.existsByNickname(nickname)) {
            throw new BusinessException(ErrorCode.NICKNAME_CONFLICT);
        }
        user.setInitialNickname(nickname);
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.NICKNAME_CONFLICT);
        }
        return response(user);
    }

    private User find(Long id) {
        User user = users.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        user.requireActive();
        return user;
    }

    private ProfileResponse response(User user) {
        return new ProfileResponse(user.getId(), user.getNickname(),
                missions.countByUserIdAndVerifiedTrue(user.getId()), colors.countByUserId(user.getId()),
                user.getNickname() == null);
    }
}
