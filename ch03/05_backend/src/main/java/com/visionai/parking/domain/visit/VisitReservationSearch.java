package com.visionai.parking.domain.visit;

import java.util.List;

/**
 * 조건이 바뀌는 검색을 담는 사용자 정의 저장소 인터페이스.
 *
 * <p>검색 조건이 다섯 개면 메서드 이름으로 만드는 방식
 * ({@code findByHouseholdIdAndPlateNumberContainingAnd...})은 조합마다
 * 메서드를 하나씩 만들어야 해서 금세 스물몇 개가 된다. 조건이 선택적일
 * 때는 질의를 직접 짜는 편이 짧다.</p>
 */
public interface VisitReservationSearch {

    List<VisitReservation> search(VisitSearchCondition condition);

    long countBy(VisitSearchCondition condition);
}
