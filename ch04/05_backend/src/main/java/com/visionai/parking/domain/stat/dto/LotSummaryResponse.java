package com.visionai.parking.domain.stat.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 주차장 전체 현황. 대시보드 한 화면이 이 응답 하나로 그려진다.
 *
 * <p>화면이 필요한 값을 한 번에 담아 보낸다. 층별·종류별을 따로 부르게 하면
 * 호출이 세 번이 되고, 그 사이에 상태가 바뀌어 합이 맞지 않는 화면이 나온다.</p>
 *
 * @param lotId      주차장 번호
 * @param total      전체 면 수
 * @param free       잔여 면 수
 * @param occupied   점유 면 수
 * @param uncertain  판정 보류 면 수
 * @param rate       점유율
 * @param level      혼잡도 등급 코드
 * @param levelLabel 혼잡도 등급 한글
 * @param floors     층별 상세
 * @param byType     종류별 잔여
 * @param updatedAt  이 숫자를 만든 시각. 화면이 '몇 초 전'을 띄우는 근거다.
 */
public record LotSummaryResponse(
        Long lotId,
        int total,
        int free,
        int occupied,
        int uncertain,
        double rate,
        String level,
        String levelLabel,
        List<FloorCongestionResponse> floors,
        List<TypeAvailabilityResponse> byType,
        OffsetDateTime updatedAt
) {
}
