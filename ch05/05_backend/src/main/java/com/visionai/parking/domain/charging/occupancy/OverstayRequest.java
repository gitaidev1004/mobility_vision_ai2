package com.visionai.parking.domain.charging.occupancy;

import java.time.OffsetDateTime;

/**
 * 장기 점유 판정의 입력.
 *
 * <p>이 record 의 필드 구성이 이 장 전체의 설계를 요약한다. 다섯 개의 값이
 * 서로 다른 출처에서 온다.</p>
 *
 * <ul>
 *   <li>{@code chargeEndedAt} — 충전기 API. 전류가 멈춘 시각.</li>
 *   <li>{@code lastSeenAt} — 카메라. 차량을 마지막으로 본 시각.</li>
 *   <li>{@code dataGapSeconds} — 폴링 기록. 충전기 응답이 끊긴 시간.</li>
 *   <li>{@code now} — 업무 서버 시각.</li>
 *   <li>{@code adminConfirmed} — 사람. 관리자가 눈으로 확인했는지.</li>
 * </ul>
 *
 * <p>출처가 다르다는 사실이 중요하다. 충전기는 차가 떠났는지 모르고,
 * 카메라는 충전이 끝났는지 모른다. 어느 한쪽만으로는 장기 점유를 판정할
 * 수 없고, 둘 중 하나가 없을 때 무엇을 해야 하는지가 이 설계의 본체다.</p>
 *
 * @param chargerKind     충전기 종류
 * @param chargeEndedAt   충전 종료 시각(충전 중이면 null)
 * @param lastSeenAt      차량을 마지막으로 관측한 시각(관측 없으면 null)
 * @param now             판정 기준 시각
 * @param dataGapSeconds  충전기 응답 누락 시간(초)
 * @param adminConfirmed  관리자 확인 여부
 * @param registered      등록 전기차 여부(과태료 감액 대상)
 */
public record OverstayRequest(
        ChargerKind chargerKind,
        OffsetDateTime chargeEndedAt,
        OffsetDateTime lastSeenAt,
        OffsetDateTime now,
        int dataGapSeconds,
        boolean adminConfirmed,
        boolean registered
) {

    public OverstayRequest {
        if (chargerKind == null) {
            throw new IllegalArgumentException("충전기 종류는 필수다");
        }
        if (now == null) {
            throw new IllegalArgumentException("판정 기준 시각은 필수다");
        }
        if (dataGapSeconds < 0) {
            dataGapSeconds = 0;
        }
    }

    /** 가장 흔한 경우를 짧게 쓰는 보조 생성자. */
    public static OverstayRequest of(ChargerKind kind, OffsetDateTime endedAt,
                                     OffsetDateTime lastSeenAt,
                                     OffsetDateTime now) {
        return new OverstayRequest(kind, endedAt, lastSeenAt, now, 0, false, false);
    }

    /** 관리자 확인 표시만 바꾼 사본. 확인 버튼을 누른 직후에 쓴다. */
    public OverstayRequest confirmed() {
        return new OverstayRequest(chargerKind, chargeEndedAt, lastSeenAt, now,
                dataGapSeconds, true, registered);
    }
}
