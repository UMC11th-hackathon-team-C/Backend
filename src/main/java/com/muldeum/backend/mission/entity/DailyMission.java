package com.muldeum.backend.mission.entity;

import com.muldeum.backend.color.entity.Color;
import com.muldeum.backend.global.common.BaseTimeEntity;
import com.muldeum.backend.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.time.LocalDateTime;

// 일별 색상 미션 및 사진 인증(daily_missions) 테이블 매핑 엔티티
@Entity
@Table(name = "daily_missions", uniqueConstraints = {
        @UniqueConstraint(name = "uk_daily_missions_user_date", columnNames = { "user_id", "mission_date" })
})
public class DailyMission extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "color_id", nullable = false)
    private Color color;

    @Column(name = "mission_date", nullable = false)
    private LocalDate missionDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 20)
    private MissionSourceType sourceType;

    @Column(name = "is_verified", nullable = false)
    private boolean verified = false;

    @Column(name = "photo_url", length = 500)
    private String photoUrl;

    @Column(name = "extracted_hex_code", length = 7, columnDefinition = "CHAR(7)")
    private String extractedHexCode;

    @Column(name = "similarity_score")
    private Double similarityScore;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(name = "is_animation_seen", nullable = false)
    private boolean animationSeen = false;

    protected DailyMission() {
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public Color getColor() {
        return color;
    }

    public LocalDate getMissionDate() {
        return missionDate;
    }

    public MissionSourceType getSourceType() {
        return sourceType;
    }

    public boolean isVerified() {
        return verified;
    }

    public String getPhotoUrl() {
        return photoUrl;
    }

    public String getExtractedHexCode() {
        return extractedHexCode;
    }

    public Double getSimilarityScore() {
        return similarityScore;
    }

    public LocalDateTime getVerifiedAt() {
        return verifiedAt;
    }

    public boolean isAnimationSeen() {
        return animationSeen;
    }
}