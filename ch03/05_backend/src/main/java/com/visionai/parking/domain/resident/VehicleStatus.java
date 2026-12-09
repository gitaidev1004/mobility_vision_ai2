package com.visionai.parking.domain.resident;

/**
 * 입주민 등록 차량의 상태.
 *
 * <p>삭제를 실제 DELETE 로 처리하지 않고 상태로 둔다. 이사 나간 세대의
 * 차량 기록을 지워 버리면, 그 차가 두 달 전에 들어온 이력의 '등록 차량'
 * 표시가 함께 사라져 이력이 앞뒤가 맞지 않게 된다.</p>
 */
public enum VehicleStatus {

    /** 지금 유효한 등록. 부분 유일 인덱스가 이 상태에만 걸린다. */
    ACTIVE("사용 중"),
    /** 입주민이 내린 등록. */
    REMOVED("등록 해제"),
    /** 관리사무소가 막은 등록. */
    BLOCKED("사용 정지");

    private final String label;

    VehicleStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
