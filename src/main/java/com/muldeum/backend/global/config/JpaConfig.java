package com.muldeum.backend.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

// 엔티티의 생성일시·수정일시 자동 기록(JPA Auditing) 활성화
@Configuration
@EnableJpaAuditing
public class JpaConfig {
}