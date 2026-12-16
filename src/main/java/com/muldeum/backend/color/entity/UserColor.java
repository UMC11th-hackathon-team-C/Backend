package com.muldeum.backend.color.entity;

import com.muldeum.backend.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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
import java.time.LocalDateTime;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

// 회원별 색상 도감(user_colors) 테이블 매핑 엔티티
@Entity
@Table(name = "user_colors", uniqueConstraints = {
        @UniqueConstraint(name = "uk_user_colors_user_color", columnNames = { "user_id", "color_id" })
})
@EntityListeners(AuditingEntityListener.class)
public class UserColor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "color_id", nullable = false)
    private Color color;

    @Enumerated(EnumType.STRING)
    @Column(name = "acquire_type", nullable = false, length = 20)
    private AcquireType acquireType;

    @Column(name = "verify_count", nullable = false)
    private int verifyCount = 0;

    @Column(name = "representative_photo_url", length = 500)
    private String representativePhotoUrl;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_color1_id")
    private Color parentColor1;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_color2_id")
    private Color parentColor2;

    @CreatedDate
    @Column(name = "acquired_at", nullable = false, updatable = false)
    private LocalDateTime acquiredAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected UserColor() {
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

    public AcquireType getAcquireType() {
        return acquireType;
    }

    public int getVerifyCount() {
        return verifyCount;
    }

    public String getRepresentativePhotoUrl() {
        return representativePhotoUrl;
    }

    public Color getParentColor1() {
        return parentColor1;
    }

    public Color getParentColor2() {
        return parentColor2;
    }

    public LocalDateTime getAcquiredAt() {
        return acquiredAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}