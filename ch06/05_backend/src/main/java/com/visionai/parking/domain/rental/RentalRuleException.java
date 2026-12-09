package com.visionai.parking.domain.rental;

/**
 * 렌터카 업무 규칙 위반을 알리는 순수 자바 예외.
 *
 * <p>스프링의 {@code BusinessException} 과 일부러 따로 둔다. 상태 기계와 점검
 * 비교기는 JDK 만으로 시험해야 하므로 스프링 타입을 참조할 수 없다. 서비스
 * 계층이 {@link #code()} 를 보고 {@code RentalErrorCode} 로 번역한다.</p>
 */
public class RentalRuleException extends RuntimeException {

    private final String code;

    public RentalRuleException(String code, String message) {
        super(message);
        this.code = code;
    }

    /** RentalErrorCode 의 이름과 같은 문자열 */
    public String code() {
        return code;
    }
}
