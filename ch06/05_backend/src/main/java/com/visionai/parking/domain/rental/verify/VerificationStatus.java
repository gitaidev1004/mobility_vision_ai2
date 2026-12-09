package com.visionai.parking.domain.rental.verify;

/**
 * 차량번호 확인 요청의 처리 상태.
 *
 * <p>확인 요청은 반드시 끝을 봐야 한다. 열린 채로 남은 요청이 있으면 그 계약은
 * 인수도 반납도 진행되지 않는다. 그래서 상태를 세 가지로만 두고, 대기 건수를
 * 대시보드 맨 위에 올린다.</p>
 */
public enum VerificationStatus {

    /** 담당자 확인 대기 */
    PENDING("확인 대기"),
    /** 같은 차가 맞다고 확인됨 → 인수 진행 */
    APPROVED("확인 완료"),
    /** 다른 차로 확인됨 → 인수 차단 */
    REJECTED("불일치 확정");

    private final String label;

    VerificationStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public boolean closed() {
        return this != PENDING;
    }
}
