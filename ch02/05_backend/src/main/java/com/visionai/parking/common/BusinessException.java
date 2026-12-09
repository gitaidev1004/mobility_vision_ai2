package com.visionai.parking.common;

/**
 * 업무 규칙 위반을 알리는 예외.
 *
 * <p>RuntimeException 을 상속하므로 트랜잭션이 자동으로 롤백된다.
 * 서비스 계층에서 이 예외만 던지면, 응답 형식 변환은 전역 예외 처리기가
 * 모두 담당한다.</p>
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.defaultMessage());
        this.errorCode = errorCode;
    }

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public BusinessException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }
}
