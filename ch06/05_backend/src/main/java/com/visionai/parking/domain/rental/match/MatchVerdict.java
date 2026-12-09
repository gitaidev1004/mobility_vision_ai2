package com.visionai.parking.domain.rental.match;

/**
 * 예약 차량번호와 실제 인식 번호를 비교한 네 가지 판정.
 *
 * <p>이 네 값의 경계가 이 장 전체의 설계를 결정한다. 가장 중요한 구분은
 * {@link #LIKELY} 와 {@link #MISMATCH} 다. 둘을 하나로 묶으면 "차를 바꿔
 * 내준 사고"와 "카메라가 한 글자 잘못 읽은 일"을 같은 방식으로 처리하게
 * 되고, 어느 쪽으로 묶든 업무가 망가진다.</p>
 */
public enum MatchVerdict {

    /** 정확히 같고 신뢰도도 충분하다. 사람 개입 없이 인수를 진행한다. */
    EXACT(true, false),

    /** 한 글자만 다르거나 신뢰도가 모자란다. 담당자 확인 요청으로 보낸다. */
    LIKELY(false, true),

    /** 명백히 다른 번호다. 인수를 막는다. */
    MISMATCH(false, false),

    /** 번호판을 읽지 못했다. 재촬영을 요청한다. */
    UNREADABLE(false, false);

    private final boolean autoProceed;
    private final boolean needsReview;

    MatchVerdict(boolean autoProceed, boolean needsReview) {
        this.autoProceed = autoProceed;
        this.needsReview = needsReview;
    }

    /** 사람 개입 없이 인수를 진행해도 되는 판정인가. */
    public boolean autoProceed() {
        return autoProceed;
    }

    /** 담당자 확인 요청을 만들어야 하는 판정인가. */
    public boolean needsReview() {
        return needsReview;
    }

    /** 인수를 차단해야 하는 판정인가. */
    public boolean blocked() {
        return this == MISMATCH || this == UNREADABLE;
    }
}
