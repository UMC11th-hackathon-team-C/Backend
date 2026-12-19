package com.muldeum.backend.auth.service;

import com.muldeum.backend.auth.dto.LocalSignupRequest;
import com.muldeum.backend.auth.dto.LoginResponse;
import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import com.muldeum.backend.user.entity.LoginType;
import com.muldeum.backend.user.entity.User;
import com.muldeum.backend.user.repository.UserRepository;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class LocalAuthService {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;
    private final String dummyHash;

    public LocalAuthService(UserRepository users, PasswordEncoder passwords, TokenService tokens) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.dummyHash = passwords.encode("UnusedComparison123!");
    }

    public boolean loginIdAvailable(String loginId) {
        return !users.existsByLoginId(normalize(loginId));
    }

    public LoginResponse signup(LocalSignupRequest request) {
        String loginId = normalize(request.loginId());
        if (users.existsByLoginId(loginId)) {
            throw new BusinessException(ErrorCode.LOGIN_ID_CONFLICT);
        }
        if (users.existsByNickname(request.nickname())) {
            throw new BusinessException(ErrorCode.NICKNAME_CONFLICT);
        }
        User user = User.local(loginId, passwords.encode(request.password()), request.nickname());
        // saveAndFlush 자체 트랜잭션이 롤백된 뒤 충돌 원인을 조회합니다.
        try {
            user = users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            if (users.existsByLoginId(loginId)) {
                throw new BusinessException(ErrorCode.LOGIN_ID_CONFLICT);
            }
            if (users.existsByNickname(request.nickname())) {
                throw new BusinessException(ErrorCode.NICKNAME_CONFLICT);
            }
            throw e;
        }
        return tokens.issue(user);
    }

    public LoginResponse login(String loginId, String password) {
        User user = users.findByLoginId(normalize(loginId)).orElse(null);
        boolean local = user != null && user.getLoginType() == LoginType.LOCAL && !user.isWithdrawalRequested() && user.getPassword() != null;
        // 없는 아이디도 해시 비교를 수행하고 동일한 오류로 응답합니다.
        boolean matches = passwords.matches(password, local ? user.getPassword() : dummyHash);
        if (!local || !matches) {
            throw new BusinessException(ErrorCode.INVALID_LOCAL_CREDENTIALS);
        }
        return tokens.issue(user);
    }

    private String normalize(String loginId) {
        return loginId.toLowerCase(Locale.ROOT);
    }
}
