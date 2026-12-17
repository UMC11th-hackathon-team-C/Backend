package com.muldeum.backend.color.dto;

// 색상 ID·이름·HEX 코드를 담는 공통 요약 DTO
public record ColorSummary(
        Long colorId,
        String name,
        String hexCode) {
}