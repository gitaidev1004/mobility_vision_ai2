package com.visionai.parking.domain.visit;

/** 감사 로그에 남기는 행위의 종류. */
public enum AuditAction {

    CREATE("예약 생성"),
    RESCHEDULE("시간 변경"),
    CANCEL("예약 취소"),
    APPROVE("승인"),
    REJECT("반려"),
    ENTRY("입차 확인"),
    EXIT("출차 확인"),
    MANUAL_PLATE("번호 수동 확정"),
    VEHICLE_REGISTER("입주민 차량 등록"),
    VEHICLE_REMOVE("입주민 차량 삭제");

    private final String label;

    AuditAction(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
