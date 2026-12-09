package com.visionai.parking.common;

import org.springframework.http.HttpStatus;

/**
 * 업무 오류 코드의 공통 규약.
 *
 * <p>1장에서는 오류 코드를 하나의 enum 으로 두었다. 장이 늘어나면서 한 enum 에
 * 모든 도메인의 코드가 쌓이는 문제가 생겼으므로, 규약만 인터페이스로 남기고
 * 실제 코드는 도메인별 enum 으로 나눈다. 전역 예외 처리기는 이 인터페이스만
 * 알면 되므로 장마다 손댈 필요가 없다.</p>
 */
public interface ErrorCode {

    /** 응답으로 내보낼 HTTP 상태 */
    HttpStatus status();

    /** 프런트엔드가 분기에 쓰는 업무 코드 문자열 */
    String code();

    /** 사람이 읽을 기본 메시지 */
    String defaultMessage();
}
