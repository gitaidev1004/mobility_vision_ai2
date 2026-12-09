package com.visionai.parking.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.OffsetDateTime;

/**
 * 충전기 API 의 상태 응답.
 *
 * <p>{@code @JsonIgnoreProperties(ignoreUnknown = true)} 가 꼭 필요하다.
 * 충전기 펌웨어가 올라가면 필드가 늘어나는데, 그때마다 우리 서버가
 * 역직렬화 실패로 멈추면 안 된다. 모르는 필드는 버리고 아는 것만 읽는다.</p>
 *
 * @param chargerId   충전기 식별자
 * @param state       AVAILABLE / PREPARING / CHARGING / FINISHING / FAULTED
 * @param sessionId   충전기가 매긴 세션 번호(우리 세션 코드와 다르다)
 * @param plate       충전기가 아는 차량번호. 대개 비어 있다.
 * @param currentA    현재 전류. 충전 중 판단의 최종 근거다.
 * @param energyWh    적산 전력량(Wh)
 * @param socPercent  배터리 충전률
 * @param startedAt   전류가 흐르기 시작한 시각
 * @param endedAt     전류가 멈춘 시각
 * @param unpluggedAt 커넥터를 뽑은 시각
 * @param faultCode   고장 코드
 * @param reportedAt  충전기가 이 응답을 만든 시각
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ChargerStatusDto(
        String chargerId,
        String state,
        String sessionId,
        String plate,
        double currentA,
        int energyWh,
        Short socPercent,
        OffsetDateTime startedAt,
        OffsetDateTime endedAt,
        OffsetDateTime unpluggedAt,
        String faultCode,
        OffsetDateTime reportedAt
) {

    /**
     * 전류가 실제로 흐르는지.
     *
     * <p>상태 문자열만 믿지 않고 전류도 함께 본다. CHARGING 을 보고하면서
     * 전류가 0인 충전기를 실제로 만난 적이 있다. 커넥터는 꽂혔는데
     * 차량 쪽에서 충전을 멈춘 경우였다. 그 차는 '충전 중'이 아니라
     * 이미 장기 점유 후보였다.</p>
     */
    public boolean energized() {
        return "CHARGING".equals(state) && currentA > 0.5;
    }

    /** 충전기가 보고한 시각과 우리가 받은 시각의 차이(초). */
    public long stalenessSeconds(OffsetDateTime now) {
        if (reportedAt == null) {
            return Long.MAX_VALUE / 2;
        }
        return Math.max(0L, java.time.Duration.between(reportedAt, now)
                .getSeconds());
    }
}
