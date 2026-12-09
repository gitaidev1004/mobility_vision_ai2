package com.visionai.parking.ai;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI 추론 서버 연동 설정.
 *
 * @param baseUrl        AI 서버 주소
 * @param verifyPath     차량 확인 경로
 * @param rematchPath    번호 재대조 경로
 * @param serviceToken   AI 서버가 요구하는 공유 키
 * @param connectTimeout 연결 제한 시간
 * @param readTimeout    응답 대기 제한 시간
 */
@ConfigurationProperties(prefix = "ai")
public record AiProperties(String baseUrl, String verifyPath, String rematchPath,
                           String serviceToken, Duration connectTimeout,
                           Duration readTimeout) {

    public AiProperties {
        if (verifyPath == null) {
            verifyPath = "/api/v1/visit/verify";
        }
        if (rematchPath == null) {
            rematchPath = "/api/v1/visit/rematch";
        }
        if (connectTimeout == null) {
            connectTimeout = Duration.ofSeconds(2);
        }
        // 출입구 단말은 차단기 앞에 차를 세워 놓고 기다린다. 응답이 5초를
        // 넘으면 운전자가 경적을 울린다. 길게 잡아 봐야 민원만 늘어난다.
        if (readTimeout == null) {
            readTimeout = Duration.ofSeconds(5);
        }
    }
}
