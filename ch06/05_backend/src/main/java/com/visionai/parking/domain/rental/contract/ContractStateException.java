package com.visionai.parking.domain.rental.contract;

import com.visionai.parking.domain.rental.RentalRuleException;

/**
 * 계약 상태 전이 규칙을 어겼을 때 던지는 예외.
 *
 * <p>스프링의 {@code BusinessException} 을 쓰지 않는다. 상태 기계를 순수
 * 자바로 유지해야 JDK 만으로 전이 표 전체를 돌려볼 수 있기 때문이다.
 * 서비스 계층이 이 예외를 잡아 업무 오류 코드로 번역한다.</p>
 */
public class ContractStateException extends RentalRuleException {

    public ContractStateException(String code, String message) {
        super(code, message);
    }
}
