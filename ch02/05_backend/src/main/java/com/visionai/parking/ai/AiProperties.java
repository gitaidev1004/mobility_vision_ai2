package com.visionai.parking.ai;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI 추론 서버 연동 설정값.
 *
 * <p>application.yml 의 {@code ai.*} 항목이 이 record 에 그대로 들어온다.
 * 주소를 코드에 적지 않으므로 개발·운영 서버를 환경 변수만으로 바꿀 수 있다.</p>
 *
 * @param baseUrl        AI 서버 기본 주소
 * @param connectTimeout 연결 제한 시간
 * @param readTimeout    응답 대기 제한 시간
 * @param platePath      번호판 인식 API 경로
 */
@ConfigurationProperties(prefix = "ai")
public record AiProperties(
        String baseUrl,
        Duration connectTimeout,
        Duration readTimeout,
        String platePath
) {

    public AiProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "http://localhost:8000";
        }
        if (connectTimeout == null) {
            connectTimeout = Duration.ofSeconds(2);
        }
        if (readTimeout == null) {
            readTimeout = Duration.ofSeconds(10);
        }
        if (platePath == null || platePath.isBlank()) {
            platePath = "/api/v1/recognition/plate";
        }
    }
}
