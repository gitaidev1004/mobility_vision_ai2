package com.visionai.parking.domain.occupancy.policy;

/**
 * 주차면 한 칸에 대한 한 프레임의 판정 결과.
 *
 * @param slotCode      주차면 번호
 * @param state         판정 상태
 * @param rawIoa        가장 많이 덮은 차량과의 IoA(조정 전)
 * @param effectiveIoa  선 침범 조정을 거친 IoA
 * @param straddling    선에 걸친 차량이 있는가
 * @param merged        두 대가 한 덩어리로 탐지됐는가
 * @param vehicleIndex  판정에 쓰인 차량 박스 번호(-1 이면 없음)
 */
public record OccupancyReading(
        String slotCode,
        SlotState state,
        double rawIoa,
        double effectiveIoa,
        boolean straddling,
        boolean merged,
        int vehicleIndex
) {

    /** 화면과 로그에 쓰는 표시 문자열. */
    public String label() {
        return straddling ? "STRADDLING" : state.name();
    }
}
