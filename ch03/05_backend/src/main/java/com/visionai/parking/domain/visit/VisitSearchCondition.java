package com.visionai.parking.domain.visit;

import java.time.OffsetDateTime;

/**
 * 방문 이력 검색 조건.
 *
 * <p>record 로 두고 {@code forHousehold} 가 새 객체를 만들어 돌려준다.
 * 조건 객체를 제자리에서 고치게 두면, 접근 정책이 세대 번호를 덮어썼는지
 * 아닌지를 호출 순서로만 알 수 있게 된다. 불변으로 두면 '덮어쓴 결과를
 * 받아서 쓴다'가 코드에 드러난다.</p>
 *
 * @param householdId 세대 번호. null 이면 전체(관리사무소 전용)
 * @param plateNumber 차량번호 일부
 * @param status      예약 상태. null 이면 전체
 * @param from        조회 시작 시각
 * @param to          조회 종료 시각
 */
public record VisitSearchCondition(Long householdId, String plateNumber,
                                   VisitStatus status, OffsetDateTime from,
                                   OffsetDateTime to) {

    /** 세대 제한을 덧씌운 새 조건을 만든다. 사용자가 보낸 값은 버린다. */
    public VisitSearchCondition forHousehold(Long id) {
        return new VisitSearchCondition(id, plateNumber, status, from, to);
    }

    /** 세대 제한이 걸려 있는가. 질의를 고를 때 쓴다. */
    public boolean isNarrowed() {
        return householdId != null;
    }
}
