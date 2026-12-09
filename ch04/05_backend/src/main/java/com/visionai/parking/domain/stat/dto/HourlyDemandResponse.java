package com.visionai.parking.domain.stat.dto;

/**
 * 시간대별 주차 수요 한 칸.
 *
 * <p>{@code parked} 는 그 시각까지의 순증 누적, 곧 재차 대수다. 입차와
 * 출차를 따로 보여 주는 것만으로는 "언제 가장 붐비는가"를 알 수 없다.
 * 입차가 가장 많은 시각과 가장 붐비는 시각은 두어 시간쯤 어긋난다.</p>
 *
 * @param hour       0~23
 * @param entry      그 시간대 입차 건수
 * @param exit       그 시간대 출차 건수
 * @param net        입차 - 출차
 * @param parked     그 시각까지의 누적 재차 대수
 * @param avgRate    그 시간대 평균 점유율
 */
public record HourlyDemandResponse(
        int hour,
        long entry,
        long exit,
        long net,
        long parked,
        double avgRate
) {
}
