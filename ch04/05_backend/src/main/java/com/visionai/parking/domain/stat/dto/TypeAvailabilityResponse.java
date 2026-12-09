package com.visionai.parking.domain.stat.dto;

/**
 * 주차면 종류별 잔여 공간.
 *
 * <p>전체 12면이 남았어도 장애인 전용이 0면이면 그 이용자에게는 만차다.
 * 종류별 숫자를 따로 보내지 않으면 화면이 그 사실을 보여 줄 방법이 없다.</p>
 *
 * @param type      NORMAL / DISABLED / EV
 * @param typeLabel 일반 / 장애인 전용 / 전기차 전용
 * @param total     그 종류의 전체 면 수
 * @param free      잔여 면 수
 */
public record TypeAvailabilityResponse(
        String type,
        String typeLabel,
        int total,
        int free
) {
}
