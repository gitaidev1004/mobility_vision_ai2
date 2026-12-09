package com.visionai.parking.domain.rental.inspection;

/**
 * 차량 점검 항목.
 *
 * <p>항목을 자유 문자열로 두면 인수 때 "앞범퍼"로 적고 반납 때 "프런트 범퍼"로
 * 적어 비교가 불가능해진다. 비교가 목적인 데이터는 반드시 닫힌 집합이어야
 * 한다. 항목을 늘리고 싶으면 여기에 추가하고 DB 의 ENUM 타입도 함께 늘린다.</p>
 */
public enum InspectionItem {

    EXTERIOR_FRONT("외관-전면", true),
    EXTERIOR_REAR("외관-후면", true),
    EXTERIOR_LEFT("외관-좌측", true),
    EXTERIOR_RIGHT("외관-우측", true),
    GLASS("유리·거울", true),
    TIRE("타이어", true),
    INTERIOR("실내 상태", true),
    ACCESSORY("비품", false),
    ODOMETER("주행거리", false),
    FUEL("연료량", false);

    private final String label;
    private final boolean photoRequired;

    InspectionItem(String label, boolean photoRequired) {
        this.label = label;
        this.photoRequired = photoRequired;
    }

    public String label() {
        return label;
    }

    /** 사진을 반드시 찍어야 하는 항목인가. 주행거리·연료량은 계기판 사진 하나로 갈음한다. */
    public boolean photoRequired() {
        return photoRequired;
    }

    /** 외관 손상 계열인가. 확인서의 손상 목록에 올릴지 판단한다. */
    public boolean exterior() {
        return name().startsWith("EXTERIOR") || this == GLASS;
    }

    /** 사진 저장 경로의 세 번째 칸에 쓰는 값 */
    public String pathSegment() {
        return name().toLowerCase();
    }
}
