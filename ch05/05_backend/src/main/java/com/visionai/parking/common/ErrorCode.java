package com.visionai.parking.common;

import org.springframework.http.HttpStatus;

/**
 * 업무 오류 코드가 지켜야 할 모양.
 *
 * <p>인터페이스로 둔 이유는 장마다 고유한 오류가 있기 때문이다. 5장의
 * "예약이 겹칩니다"는 다른 장에 없고, 3장의 "방문 승인이 만료됐습니다"는
 * 5장에 없다. 하나의 enum 에 전부 몰아넣으면 장이 늘 때마다 공통 파일이
 * 부풀고, 한 장의 수정이 다른 장의 빌드를 깬다.</p>
 *
 * <p>자바 enum 은 상속할 수 없지만 인터페이스는 구현할 수 있다. 전역 예외
 * 처리기는 이 인터페이스만 알면 되므로, 새 장이 자기 코드를 추가해도
 * 공통 코드는 한 줄도 바뀌지 않는다.</p>
 */
public interface ErrorCode {

    /** 이 오류에 대응하는 HTTP 상태. */
    HttpStatus status();

    /** 사람이 읽을 기본 메시지. */
    String defaultMessage();

    /** 코드 이름. enum 이 구현하면 자동으로 채워진다. */
    String name();
}
