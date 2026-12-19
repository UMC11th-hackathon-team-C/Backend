package com.muldeum.backend.global.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// 모든 날짜 계산을 한국 표준시(KST) 기준으로 통일하기 위한 Clock 빈 설정
@Configuration
public class TimeConfig {

    public static final ZoneId KST = ZoneId.of("Asia/Seoul");

    @Bean
    public Clock kstClock() {
        return Clock.system(KST);
    }
}
