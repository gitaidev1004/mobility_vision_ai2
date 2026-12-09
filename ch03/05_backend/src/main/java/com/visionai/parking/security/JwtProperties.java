package com.visionai.parking.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT 설정값.
 *
 * <p>비밀키를 application.yml 에 그대로 적어 두면 형상 관리에 올라간다.
 * 기본값은 개발용으로만 쓰고, 운영에서는 환경 변수 JWT_SECRET 으로
 * 덮어쓴다. yml 의 {@code ${JWT_SECRET:...}} 표기가 그 뜻이다.</p>
 *
 * @param secret            HS256 서명에 쓰는 비밀키(32바이트 이상)
 * @param accessTtlSeconds  토큰 유효 시간(초)
 * @param issuer            발급자 이름
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(String secret, long accessTtlSeconds, String issuer) {

    public JwtProperties {
        if (accessTtlSeconds <= 0) {
            accessTtlSeconds = 1800;
        }
        if (issuer == null || issuer.isBlank()) {
            issuer = "visit-api";
        }
    }
}
