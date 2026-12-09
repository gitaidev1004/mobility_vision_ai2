package com.visionai.parking.domain.rental.contract;

/**
 * 렌터카 계약의 상태. 이 enum 이 전이 규칙을 직접 들고 있다.
 *
 * <pre>
 *   RESERVED ──pickUp()──▶ PICKED_UP ──giveBack()──▶ RETURNED ──close()──▶ CLOSED
 *      │
 *      └──cancel()──▶ CANCELLED
 * </pre>
 *
 * <p>전이 규칙을 서비스 클래스의 if 문으로 흩어 두면, 새 API 를 하나 만들 때마다
 * 검사를 빠뜨린다. 상태 값 자신에게 "지금 인수해도 되느냐"를 묻게 만들면 검사를
 * 잊을 수가 없다. 특히 중복 인수와 중복 반납은 현장에서 실제로 자주 들어오는
 * 요청이다. 담당자가 저장 버튼을 두 번 누르거나, 통신이 끊겨 같은 요청이 다시
 * 오기 때문이다.</p>
 */
public enum ContractStatus {

    /** 예약 완료. 아직 차를 내주지 않았다. */
    RESERVED("예약"),
    /** 인수 완료. 고객이 차를 가져갔다. */
    PICKED_UP("인수"),
    /** 반납 완료. 차는 돌아왔지만 정산·점검 확인이 남았다. */
    RETURNED("반납"),
    /** 계약 종료. 더 이상 바뀌지 않는다. */
    CLOSED("종료"),
    /** 예약 취소. 인수 전에만 가능하다. */
    CANCELLED("취소");

    private final String label;

    ContractStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 더 이상 상태가 바뀌지 않는 최종 상태인가. */
    public boolean terminal() {
        return this == CLOSED || this == CANCELLED;
    }

    public boolean canPickUp() {
        return this == RESERVED;
    }

    public boolean canGiveBack() {
        return this == PICKED_UP;
    }

    public boolean canClose() {
        return this == RETURNED;
    }

    public boolean canCancel() {
        return this == RESERVED;
    }

    /** 차량이 고객에게 나가 있는 상태인가. 차량 가용 재고 계산에 쓴다. */
    public boolean vehicleOut() {
        return this == PICKED_UP;
    }

    /** 같은 차량의 다른 예약을 막아야 하는 상태인가. DB 부분 유일 인덱스와 짝을 맞춘다. */
    public boolean occupying() {
        return this == RESERVED || this == PICKED_UP;
    }

    public ContractStatus pickUp() {
        if (!canPickUp()) {
            throw fail(this == PICKED_UP || this == RETURNED || this == CLOSED
                            ? "ALREADY_PICKED_UP" : "CONTRACT_STATE_INVALID",
                    "인수");
        }
        return PICKED_UP;
    }

    public ContractStatus giveBack() {
        if (!canGiveBack()) {
            throw fail(this == RETURNED || this == CLOSED
                            ? "ALREADY_RETURNED"
                            : (this == RESERVED ? "NOT_PICKED_UP_YET" : "CONTRACT_STATE_INVALID"),
                    "반납");
        }
        return RETURNED;
    }

    public ContractStatus close() {
        if (!canClose()) {
            throw fail("CONTRACT_STATE_INVALID", "계약 종료");
        }
        return CLOSED;
    }

    public ContractStatus cancel() {
        if (!canCancel()) {
            throw fail("CONTRACT_STATE_INVALID", "예약 취소");
        }
        return CANCELLED;
    }

    private ContractStateException fail(String code, String action) {
        return new ContractStateException(code,
                String.format("%s 상태의 계약은 %s 처리할 수 없다", label, action));
    }
}
