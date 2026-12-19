package com.muldeum.backend.auth.service;

import com.muldeum.backend.auth.dto.LoginResponse;
import com.muldeum.backend.user.entity.User;
import com.muldeum.backend.user.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final KakaoClient kakao;
    private final UserRepository users;
    private final TokenService tokens;

    public AuthService(KakaoClient kakao, UserRepository users, TokenService tokens) {
        this.kakao = kakao;
        this.users = users;
        this.tokens = tokens;
    }

    public LoginResponse login(String token) {
        String kakaoId = kakao.verify(token);
        User user = users.findByKakaoId(kakaoId).orElseGet(() -> register(kakaoId));
        user.requireActive();
        return tokens.issue(user);
    }

    // 가입 중복 요청이 경쟁하면 UNIQUE 제약으로 막고, 먼저 생성된 회원을 사용합니다.
    private User register(String kakaoId) {
        try {
            return users.saveAndFlush(User.kakao(kakaoId));
        } catch (DataIntegrityViolationException e) {
            return users.findByKakaoId(kakaoId).orElseThrow(() -> e);
        }
    }
}
