package com.visionai.parking.domain.rental.vehicle;

/**
 * 렌터카 차량의 운용 상태.
 *
 * <p>계약 상태와 차량 상태를 따로 두는 이유가 있다. 계약이 끝나도 차는 바로
 * 다음 고객에게 나갈 수 없다. 세차와 점검이 끝나야 한다. 둘을 한 값으로
 * 묶으면 "반납은 됐지만 아직 못 빌려주는 차"를 표현할 수 없다.</p>
 */
public enum VehicleStatus {

    /** 대여 가능 */
    AVAILABLE("대여 가능", true),
    /** 예약됨(아직 출고 전) */
    RESERVED("예약", false),
    /** 대여 중 */
    RENTED("대여 중", false),
    /** 정비·세차 중 */
    MAINTENANCE("정비 중", false),
    /** 운행 정지 */
    RETIRED("운행 정지", false);

    private final String label;
    private final boolean rentable;

    VehicleStatus(String label, boolean rentable) {
        this.label = label;
        this.rentable = rentable;
    }

    public String label() {
        return label;
    }

    public boolean rentable() {
        return rentable;
    }
}
