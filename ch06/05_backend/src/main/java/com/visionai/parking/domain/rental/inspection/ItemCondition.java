package com.visionai.parking.domain.rental.inspection;

/**
 * 점검 항목의 상태. 등급에 순서가 있어야 "나빠졌는지"를 판정할 수 있다.
 *
 * <p>처음에는 상태를 OK 와 NG 두 값으로만 두었다. 그러니 인수 때 긁힘이 있던
 * 문짝이 반납 때 찌그러져 돌아와도 둘 다 NG 여서 변화가 잡히지 않았다.
 * 등급에 숫자를 매기고 나서야 "악화"를 자동으로 뽑을 수 있게 됐다.</p>
 */
public enum ItemCondition {

    /** 이상 없음 */
    OK(0, "정상"),
    /** 오염·먼지 */
    DIRTY(1, "오염"),
    /** 긁힘 */
    SCRATCH(2, "긁힘"),
    /** 찌그러짐 */
    DENT(3, "찌그러짐"),
    /** 파손 */
    BROKEN(4, "파손"),
    /** 분실(비품) */
    MISSING(5, "분실");

    private final int severity;
    private final String label;

    ItemCondition(int severity, String label) {
        this.severity = severity;
        this.label = label;
    }

    public int severity() {
        return severity;
    }

    public String label() {
        return label;
    }

    /** 손상으로 볼 상태인가. 오염은 손상이 아니라 청소비 대상이다. */
    public boolean damaged() {
        return severity >= SCRATCH.severity;
    }

    /** 다른 상태보다 나쁜가. */
    public boolean worseThan(ItemCondition other) {
        return severity > other.severity;
    }
}
