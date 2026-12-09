package com.visionai.parking.ai;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI 추론 서버 연동 설정.
 *
 * @param baseUrl        AI 서버 주소
 * @param connectTimeout 연결 제한 시간
 * @param readTimeout    응답 대기 제한 시간
 * @param matchPath      번호 비교 API 경로
 * @param platePath      번호 인식 API 경로
 */
@ConfigurationProperties(prefix = "ai")
public record AiProperties(String baseUrl, Duration connectTimeout,
                           Duration readTimeout, String matchPath, String platePath) {
}
