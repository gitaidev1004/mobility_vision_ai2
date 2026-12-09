package com.visionai.parking.domain.rental.handover;

/**
 * 인수·반납 구분.
 *
 * <p>두 이벤트는 기록하는 항목이 거의 같다. 그래서 테이블과 엔티티를 하나로
 * 두고 이 구분으로 나눈다. 점검 결과를 비교할 때 "인수 때의 그 항목"과
 * "반납 때의 그 항목"을 짝지어야 하므로, 구분 값이 사진 경로 규칙에도
 * 그대로 들어간다.</p>
 */
public enum HandoverType {

    /** 차량 인수(고객이 차를 받아 가는 시점) */
    PICKUP("인수"),
    /** 차량 반납(고객이 차를 돌려주는 시점) */
    RETURN("반납");

    private final String label;

    HandoverType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 사진 저장 경로의 두 번째 칸에 쓰는 값 */
    public String pathSegment() {
        return name();
    }
}
