package com.muldeum.backend.auth.service;

import com.muldeum.backend.auth.dto.LoginResponse;
import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import com.muldeum.backend.user.entity.User;
import com.muldeum.backend.user.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TokenService {
    private final JwtEncoder encoder;
    private final UserRepository users;
    private final long ttl;
    private final long refreshTtl;
    private final SecureRandom random = new SecureRandom();

    public TokenService(JwtEncoder encoder, UserRepository users,
                        @Value("${auth.jwt.ttl-seconds:3600}") long ttl,
                        @Value("${auth.jwt.refresh-ttl-seconds:1209600}") long refreshTtl) {
        if (ttl < 60 || ttl > 86400) {
            throw new IllegalArgumentException("JWT TTL must be between 60 and 86400 seconds");
        }
        if (refreshTtl < ttl || refreshTtl > 7776000) {
            throw new IllegalArgumentException("Refresh TTL must be at least JWT TTL and at most 90 days");
        }
        this.encoder = encoder;
        this.users = users;
        this.ttl = ttl;
        this.refreshTtl = refreshTtl;
    }

    @Transactional
    public LoginResponse issue(User member) {
        User user = users.findByIdForUpdate(member.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        user.requireActive();
        return rotate(user);
    }

    @Transactional
    public LoginResponse refresh(String presented) {
        Long id = userId(presented);
        if (id == null) { throw invalidRefresh(); }
        User user = users.findByIdForUpdate(id).orElseThrow(this::invalidRefresh);
        Instant expiry = user.getRefreshTokenExpiresAt();
        if (user.isWithdrawalRequested() || expiry == null || !expiry.isAfter(Instant.now())
                || !matches(user, presented)) {
            throw invalidRefresh();
        }
        // 동일 회원 행 잠금 안에서 검증·교체하므로 한 토큰의 동시 갱신은 한 번만 성공.
        return rotate(user);
    }

    @Transactional
    public void logout(String presented) {
        Long id = userId(presented);
        if (id == null) { return; }
        users.findByIdForUpdate(id).ifPresent(user -> {
            // 오래된 세션의 로그아웃으로 최신 로그인 세션을 폐기하지 않음.
            if (matches(user, presented)) { user.clearRefreshToken(); }
        });
    }

    private LoginResponse rotate(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("muldeum")
                .subject(user.getId().toString()).id(UUID.randomUUID().toString())
                .issuedAt(now).expiresAt(now.plusSeconds(ttl)).build();
        String access = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String refresh = user.getId() + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        user.replaceRefreshToken(hash(refresh), now.plusSeconds(refreshTtl));
        return new LoginResponse(access, "Bearer", ttl, user.getNickname() == null, refresh, refreshTtl);
    }

    private Long userId(String token) {
        if (token == null || token.length() > 256) { return null; }
        int separator = token.indexOf('.');
        if (separator < 1) { return null; }
        try {
            long id = Long.parseLong(token.substring(0, separator));
            return id > 0 ? id : null;
        } catch (NumberFormatException error) { return null; }
    }

    private boolean matches(User user, String presented) {
        return user.getRefreshToken() != null && MessageDigest.isEqual(
                user.getRefreshToken().getBytes(StandardCharsets.US_ASCII),
                hash(presented).getBytes(StandardCharsets.US_ASCII));
    }

    private String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException error) { throw new IllegalStateException(error); }
    }

    private BusinessException invalidRefresh() { return new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN); }
}
