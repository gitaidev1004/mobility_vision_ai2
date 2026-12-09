package com.visionai.parking.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 충전기 API 클라이언트 — 재시도·지수 백오프·타임아웃.
 *
 * <p>파이썬 쪽 {@code charger_client.py} 와 같은 규칙을 자바로 구현한
 * 것이다. 두 벌을 두는 까닭은 역할이 다르기 때문이다. 파이썬 쪽은
 * 폴링 작업자가 쓰고, 이쪽은 관리자가 화면에서 "지금 상태 새로고침"을
 * 눌렀을 때처럼 즉시 응답이 필요한 경로에서 쓴다.</p>
 *
 * <p>재시도하면 안 되는 실패를 구분하는 것이 핵심이다. 4xx 는 다시
 * 보내도 같은 답이 온다. 고장난 충전기 한 대 때문에 폴링 주기가 세
 * 배로 늘어나는 일을 막으려면 이 구분이 반드시 있어야 한다.</p>
 */
@Component
public class ChargerApiClient {

    private static final Logger log =
            LoggerFactory.getLogger(ChargerApiClient.class);

    private final RestClient restClient;
    private final ChargerApiProperties properties;

    public ChargerApiClient(RestClient.Builder builder,
                            ChargerApiProperties properties) {
        this.properties = properties;
        this.restClient = builder.baseUrl(properties.baseUrl()).build();
    }

    public ChargerStatusDto status(String chargerCode) {
        return call("GET /chargers/" + chargerCode + "/status",
                () -> restClient.get()
                        .uri("/chargers/{id}/status", chargerCode)
                        .retrieve()
                        .body(ChargerStatusDto.class));
    }

    public List<ChargerStatusDto> listAll() {
        ChargerListDto body = call("GET /chargers",
                () -> restClient.get().uri("/chargers").retrieve()
                        .body(ChargerListDto.class));
        return body == null ? List.of() : body.chargers();
    }

    public ChargerStatusDto stop(String chargerCode) {
        return call("POST /chargers/" + chargerCode + "/stop",
                () -> restClient.post()
                        .uri("/chargers/{id}/stop", chargerCode)
                        .retrieve()
                        .body(ChargerStatusDto.class));
    }

    /**
     * 재시도를 감싼 한 번의 논리적 호출.
     *
     * <p>지터(흔들림)를 넣은 이유가 있다. 충전소가 여러 곳이면 서버가
     * 같은 시각에 모든 충전기를 때린다. 실패도 같은 시각에 나므로,
     * 고정 간격으로 재시도하면 재시도도 한꺼번에 몰린다. 간격을 무작위로
     * 흔들어야 부하가 퍼진다.</p>
     */
    private <T> T call(String label, java.util.function.Supplier<T> action) {
        RuntimeException last = null;
        for (int attempt = 1; attempt <= properties.maxAttempts(); attempt++) {
            try {
                return action.get();
            } catch (RestClientResponseException exc) {
                if (exc.getStatusCode().is4xxClientError()) {
                    // 다시 보내도 같다. 즉시 포기한다.
                    throw new ChargerRejectedException(label,
                            exc.getStatusCode().value(), attempt - 1);
                }
                last = exc;
            } catch (RuntimeException exc) {
                last = exc;
            }
            if (attempt < properties.maxAttempts()) {
                sleep(backoff(attempt), label, attempt);
            }
        }
        if (last instanceof org.springframework.web.client.ResourceAccessException) {
            throw new ChargerTimeoutException(label,
                    properties.maxAttempts() - 1, last);
        }
        throw new ChargerApiException(label, properties.maxAttempts() - 1, last);
    }

    private Duration backoff(int attempt) {
        long base = properties.baseBackoff().toMillis()
                * (long) Math.pow(2, attempt - 1);
        long capped = Math.min(base, properties.maxBackoff().toMillis());
        long jitter = (long) (capped * 0.25);
        long spread = jitter == 0 ? 0
                : ThreadLocalRandom.current().nextLong(-jitter, jitter + 1);
        return Duration.ofMillis(Math.max(0, capped + spread));
    }

    private void sleep(Duration wait, String label, int attempt) {
        log.warn("{} 실패 — {}회차, {}ms 후 재시도", label, attempt,
                wait.toMillis());
        try {
            Thread.sleep(wait.toMillis());
        } catch (InterruptedException exc) {
            Thread.currentThread().interrupt();
            throw new ChargerApiException(label, attempt, exc);
        }
    }

    /** 충전기 목록 응답 봉투. */
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    public record ChargerListDto(String stationId,
                                 List<ChargerStatusDto> chargers) {
    }

    /** 연동 실패의 최상위. 몇 번 재시도했는지를 들고 다닌다. */
    public static class ChargerApiException extends RuntimeException {
        private final int retries;

        public ChargerApiException(String label, int retries, Throwable cause) {
            super(label + " 실패(재시도 " + retries + "회)", cause);
            this.retries = retries;
        }

        public int retries() {
            return retries;
        }
    }

    /** 응답이 오지 않았다. 재시도 대상이다. */
    public static class ChargerTimeoutException extends ChargerApiException {
        public ChargerTimeoutException(String label, int retries,
                                       Throwable cause) {
            super(label + " 응답 없음", retries, cause);
        }
    }

    /** 충전기가 업무 규칙으로 거절했다. 재시도 대상이 아니다. */
    public static class ChargerRejectedException extends ChargerApiException {
        private final int status;

        public ChargerRejectedException(String label, int status, int retries) {
            super(label + " 거절 HTTP " + status, retries, null);
            this.status = status;
        }

        public int status() {
            return status;
        }
    }
}
