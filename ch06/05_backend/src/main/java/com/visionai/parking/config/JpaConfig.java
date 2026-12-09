package com.visionai.parking.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * JPA 보조 설정.
 *
 * <p>{@code @EnableJpaAuditing} 을 켜야 {@code @CreatedDate},
 * {@code @LastModifiedDate} 가 동작한다. 이 한 줄을 빠뜨려서 생성 시각이
 * null 로 저장되는 일이 매우 흔하다.</p>
 */
@Configuration
@EnableJpaAuditing
public class JpaConfig {
}
