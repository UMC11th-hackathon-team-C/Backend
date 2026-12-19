package com.muldeum.backend.color.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

// 색상(colors) 마스터 테이블 매핑 엔티티 (기본 12색 및 조합 생성 색상)
@Entity
@Table(name = "colors")
@EntityListeners(AuditingEntityListener.class)
public class Color {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "hex_code", nullable = false, unique = true, length = 7, columnDefinition = "CHAR(7)")
    private String hexCode;

    @Column(name = "name", length = 100)
    private String name;

    @Column(name = "is_default_palette", nullable = false)
    private boolean defaultPalette = false;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Color() {
    }

    public Color(String hexCode, String name, boolean defaultPalette) {
        this.hexCode = hexCode;
        this.name = name;
        this.defaultPalette = defaultPalette;
    }

    // 시드 데이터 동기화 시 최신 도감 색상명 반영
    public void updateName(String name) {
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public String getHexCode() {
        return hexCode;
    }

    public String getName() {
        return name;
    }

    public boolean isDefaultPalette() {
        return defaultPalette;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}