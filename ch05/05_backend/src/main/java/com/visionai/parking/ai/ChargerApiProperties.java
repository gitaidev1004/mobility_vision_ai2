package com.visionai.parking.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 충전기 API 연동 설정.
 *
 * <p>값을 코드에 박지 않고 설정으로 뺀 이유는, 현장마다 통신 품질이
 * 전혀 다르기 때문이다. 광케이블이 들어간 신축 건물과 LTE 모뎀을 쓰는
 * 노외 주차장은 타임아웃을 같게 둘 수 없다.</p>
 *
 * @param baseUrl     충전기 API 주소. 모의 서버는 http://127.0.0.1:8701
 * @param apiKey      인증 키. 실제 사업자 API 는 대개 요구한다.
 * @param maxAttempts 최초 1회를 포함한 최대 시도 횟수
 * @param connectTimeout 연결 제한
 * @param readTimeout    응답 대기 제한
 * @param baseBackoff    첫 재시도 전 대기
 * @param maxBackoff     대기 상한
 * @param gapLimit       이 시간을 넘겨 응답이 없으면 상태를 모른다고 본다
 */
@ConfigurationProperties(prefix = "charger.api")
public record ChargerApiProperties(
        String baseUrl,
        String apiKey,
        int maxAttempts,
        Duration connectTimeout,
        Duration readTimeout,
        Duration baseBackoff,
        Duration maxBackoff,
        Duration gapLimit
) {

    public ChargerApiProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "http://127.0.0.1:8701";
        }
        if (maxAttempts <= 0) {
            maxAttempts = 3;
        }
        if (connectTimeout == null) {
            connectTimeout = Duration.ofSeconds(2);
        }
        if (readTimeout == null) {
            readTimeout = Duration.ofSeconds(2);
        }
        if (baseBackoff == null) {
            baseBackoff = Duration.ofMillis(400);
        }
        if (maxBackoff == null) {
            maxBackoff = Duration.ofSeconds(3);
        }
        if (gapLimit == null) {
            gapLimit = Duration.ofMinutes(10);
        }
    }
}
