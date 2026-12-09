package com.visionai.parking.domain.slot.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 주차면 한 칸의 정의와 현재 상태.
 *
 * <p>배치도 화면이 이 응답만으로 면을 그리고 색을 칠한다. 다각형과 상태를
 * 따로 부르게 하면 두 호출 사이에 상태가 바뀌어, 면은 열 개인데 색은 아홉
 * 개만 오는 화면이 나온다.</p>
 *
 * @param slotId       주차면 번호(내부)
 * @param slotCode     주차면 번호(표시)
 * @param slotType     NORMAL / DISABLED / EV
 * @param typeLabel    일반 / 장애인 전용 / 전기차 전용
 * @param polygon      화면 좌표 다각형
 * @param displayOrder 배치도 순서
 * @param active       사용 중인가
 * @param state        FREE / OCCUPIED / UNCERTAIN
 * @param straddling   선에 걸친 차량이 있는가
 * @param plateNumber  그 면에 선 차의 번호(없으면 null)
 * @param lastIoa      마지막 판정의 IoA
 * @param sinceAt      이 상태가 된 시각
 */
public record SlotResponse(
        Long slotId,
        String slotCode,
        String slotType,
        String typeLabel,
        List<List<Double>> polygon,
        int displayOrder,
        boolean active,
        String state,
        boolean straddling,
        String plateNumber,
        BigDecimal lastIoa,
        OffsetDateTime sinceAt
) {
}
