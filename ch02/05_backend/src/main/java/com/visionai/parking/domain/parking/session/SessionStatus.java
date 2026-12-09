package com.visionai.parking.domain.parking.session;

/**
 * 주차 세션 상태.
 *
 * <p>OPEN 은 '아직 나가지 않은 차'다. 이 상태의 의미가 중요하다. 데이터베이스
 * 쪽 부분 유일 인덱스가 {@code WHERE status = 'OPEN'} 조건으로 걸려 있어,
 * 한 주차장에 같은 차량의 OPEN 세션은 하나뿐이다. 상태를 문자열로 아무렇게나
 * 바꾸면 그 제약이 무력해진다.</p>
 */
public enum SessionStatus {
    /** 입차했고 아직 출차하지 않음 */
    OPEN,
    /** 출차와 요금 계산이 끝남 */
    CLOSED,
    /** 잘못 만들어진 세션을 관리자가 취소함 */
    CANCELLED
}
