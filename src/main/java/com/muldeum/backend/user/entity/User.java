package com.muldeum.backend.user.entity;

import com.muldeum.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

// 회원(users) 테이블 매핑 엔티티 (단방향 설계이므로 하위 컬렉션을 두지 않음)
@Entity
@Table(name = "users")
public class User extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "login_type", nullable = false, length = 20)
    private LoginType loginType = LoginType.LOCAL;

    @Column(name = "login_id", unique = true, length = 50)
    private String loginId;

    @Column(name = "password", length = 255)
    private String password;

    @Column(name = "kakao_id", unique = true, length = 100)
    private String kakaoId;

    @Column(name = "nickname", unique = true, length = 20)
    private String nickname;

    @Column(name = "mix_count_used", nullable = false)
    private int mixCountUsed = 0;

    @Column(name = "last_mixed_date")
    private LocalDate lastMixedDate;

    @Column(name = "refresh_token", length = 512)
    private String refreshToken;

    @Column(name = "refresh_token_expires_at")
    private java.time.Instant refreshTokenExpiresAt;

    public java.time.Instant getRefreshTokenExpiresAt() { return refreshTokenExpiresAt; }

    public void replaceRefreshToken(String hash, java.time.Instant expiresAt) {
        this.refreshToken = hash;
        this.refreshTokenExpiresAt = expiresAt;
    }

    public void clearRefreshToken() { replaceRefreshToken(null, null); }

    @Column(name = "fcm_token", length = 512)
    private String fcmToken;

    @Column(name = "withdrawal_requested", nullable = false, columnDefinition = "boolean default false")
    private boolean withdrawalRequested = false;

    public boolean isWithdrawalRequested() { return withdrawalRequested; }

    public void requestWithdrawal() { this.withdrawalRequested = true; clearRefreshToken(); }

    public void requireActive() {
        if (withdrawalRequested) {
            throw new com.muldeum.backend.global.exception.BusinessException(
                    com.muldeum.backend.global.exception.ErrorCode.UNAUTHORIZED);
        }
    }

    protected User() {
    }

    public static User kakao(String kakaoId) {
        User user = new User();
        user.loginType = LoginType.KAKAO;
        user.kakaoId = kakaoId;
        return user;
    }

    public static User local(String loginId, String passwordHash, String nickname) {
        User user = new User();
        user.loginType = LoginType.LOCAL;
        user.loginId = loginId;
        user.password = passwordHash;
        user.nickname = nickname;
        return user;
    }

    public void setInitialNickname(String nickname) {
        this.nickname = nickname;
    }

    // 색 조합 기회 1회 사용 및 마지막 조합 날짜 기록
    public void useMixChance(LocalDate today) {
        this.mixCountUsed += 1;
        this.lastMixedDate = today;
    }

    public Long getId() {
        return id;
    }

    public LoginType getLoginType() {
        return loginType;
    }

    public String getLoginId() {
        return loginId;
    }

    public String getPassword() {
        return password;
    }

    public String getKakaoId() {
        return kakaoId;
    }

    public String getNickname() {
        return nickname;
    }

    public int getMixCountUsed() {
        return mixCountUsed;
    }

    public LocalDate getLastMixedDate() {
        return lastMixedDate;
    }

    public String getRefreshToken() {
        return refreshToken;
    }

    public String getFcmToken() {
        return fcmToken;
    }
}
