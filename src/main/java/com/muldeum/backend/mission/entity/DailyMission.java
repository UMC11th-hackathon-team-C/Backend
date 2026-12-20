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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_color1_id")
    private Color parentColor1;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_color2_id")
    private Color parentColor2;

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

    // 기본 12색 중 랜덤으로 오늘의 미션 생성
    public static DailyMission randomMission(User user, Color color, LocalDate missionDate) {
        DailyMission mission = new DailyMission();
        mission.user = user;
        mission.color = color;
        mission.missionDate = missionDate;
        mission.sourceType = MissionSourceType.RANDOM;
        return mission;
    }

    // 색 조합으로 내일의 미션 예약 생성
    public static DailyMission mixedMission(User user, Color color, LocalDate missionDate) {
        return mixedMission(user, color, missionDate, null, null);
    }

    public static DailyMission mixedMission(User user, Color color, LocalDate missionDate,
            Color parentColor1, Color parentColor2) {
        DailyMission mission = new DailyMission();
        mission.user = user;
        mission.missionDate = missionDate;
        mission.updateReservedColor(color, parentColor1, parentColor2);
        return mission;
    }

    // 미인증 상태의 내일 미션 색상을 조합 결과 색으로 갱신
    public void updateReservedColor(Color color) {
        updateReservedColor(color, null, null);
    }

    public void updateReservedColor(Color color, Color parentColor1, Color parentColor2) {
        this.color = color;
        this.sourceType = MissionSourceType.MIXED;
        this.parentColor1 = parentColor1;
        this.parentColor2 = parentColor2;
    }

    public Color getParentColor1() { return parentColor1; }
    public Color getParentColor2() { return parentColor2; }

    // 사진 색상 인증 통과 시 인증 완료 기록
    public void markVerified(String photoKey, String extractedHexCode, double similarityScore, LocalDateTime verifiedAt) {
        this.verified = true;
        this.photoUrl = photoKey;
        this.extractedHexCode = extractedHexCode;
        this.similarityScore = similarityScore;
        this.verifiedAt = verifiedAt;
    }

    // 사진만 삭제 (달력 색상과 당일 재업로드 차단을 위해 verified=true는 유지)
    public void clearPhoto() {
        this.photoUrl = null;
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