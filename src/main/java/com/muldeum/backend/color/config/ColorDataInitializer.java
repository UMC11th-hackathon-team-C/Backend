package com.muldeum.backend.color.config;

import com.muldeum.backend.color.domain.DefaultColorPalette;
import com.muldeum.backend.color.entity.Color;
import com.muldeum.backend.color.repository.ColorRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// 서버 기동 시 도감 기본 12색이 colors 테이블에 존재하도록 보장하는 시드 적재기
@Component
public class ColorDataInitializer implements ApplicationRunner {

    private final ColorRepository colorRepository;

    public ColorDataInitializer(ColorRepository colorRepository) {
        this.colorRepository = colorRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (DefaultColorPalette palette : DefaultColorPalette.values()) {
            colorRepository.findByHexCodeIgnoreCase(palette.getHexCode())
                    .ifPresentOrElse(
                            existing -> {
                                // 기존 DB에 이전 색상명이 들어있으면 최신 도감 이름으로 동기화
                                if (!palette.getDisplayName().equals(existing.getName())) {
                                    existing.updateName(palette.getDisplayName());
                                }
                            },
                            () -> colorRepository.save(
                                    new Color(palette.getHexCode(), palette.getDisplayName(), true))
                    );
        }
    }
}
