package com.visionai.parking.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/** 생성·수정 시각 자동 기록을 켠다. BaseTimeEntity 가 이 설정에 기댄다. */
@Configuration
@EnableJpaAuditing
public class JpaConfig {
}
