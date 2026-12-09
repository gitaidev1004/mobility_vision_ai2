package com.visionai.parking.domain.charging.occupancy;

/**
 * 장기 점유 판정의 결과.
 *
 * <p>판정값만 돌려주면 나중에 "왜 이렇게 나왔느냐"는 질문에 답할 수 없다.
 * 민원이 들어오면 담당자는 그 차가 몇 분을 서 있었고 허용 시간이 몇 분이며
 * 어느 근거로 넘겼다고 봤는지를 그 자리에서 말해야 한다. 그래서 중간
 * 계산값과 사람이 읽을 사유를 함께 담았다.</p>
 *
 * @param verdict       판정값
 * @param dwellMinutes  충전 완료 후 차량이 머문 시간(분)
 * @param graceMinutes  적용된 허용 체류 시간(분)
 * @param overMinutes   허용 시간을 넘긴 시간(분). 넘기지 않았으면 0.
 * @param feeAmount     과태료(원). 확정 전에는 예상 금액이다.
 * @param reason        사람이 읽을 판정 사유
 */
public record OverstayDecision(
        OverstayVerdict verdict,
        long dwellMinutes,
        int graceMinutes,
        long overMinutes,
        int feeAmount,
        String reason
) {

    /** 판정 불가. 금액은 매기지 않는다. */
    static OverstayDecision unknown(int graceMinutes, String reason) {
        return new OverstayDecision(OverstayVerdict.UNKNOWN, 0L, graceMinutes,
                0L, 0, reason);
    }

    /** 해당 없음. */
    static OverstayDecision none(int graceMinutes, String reason) {
        return new OverstayDecision(OverstayVerdict.NONE, 0L, graceMinutes,
                0L, 0, reason);
    }

    /** 알림을 보내야 하는지. */
    public boolean notifiable() {
        return verdict.notifiable();
    }

    /** 과태료를 청구할 수 있는지. */
    public boolean billable() {
        return verdict.billable();
    }

    /** 화면과 로그에 그대로 쓸 한 줄 요약. */
    public String summary() {
        return String.format("%s  체류 %d분 / 허용 %d분  초과 %d분  %,d원  (%s)",
                verdict.label(), dwellMinutes, graceMinutes, overMinutes,
                feeAmount, reason);
    }
}
