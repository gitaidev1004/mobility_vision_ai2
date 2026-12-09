package com.visionai.parking.domain.user;

/**
 * 사용자 역할.
 *
 * <p>세 가지로 끝낸다. 실무에서는 '동 대표', '청소 업체'처럼 역할을 늘리고
 * 싶은 요구가 끝없이 들어오지만, 역할이 늘면 검사해야 할 조합이 제곱으로
 * 늘어난다. 3장은 역할을 셋으로 고정하고 그 대신 '어느 세대의 것인가'라는
 * 범위 검사를 따로 둔다. 대부분의 요구는 역할이 아니라 범위의 문제다.</p>
 */
public enum UserRole {

    /** 입주민. 자기 세대의 차량과 방문 예약만 다룬다. */
    RESIDENT("입주민"),
    /** 관리사무소 직원·경비. 단지 전체를 보지만 설정은 못 바꾼다. */
    STAFF("관리직원"),
    /** 관리자. 계정과 정책까지 다룬다. */
    ADMIN("관리자");

    private final String label;

    UserRole(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 스프링 시큐리티가 기대하는 권한 문자열. */
    public String authority() {
        return "ROLE_" + name();
    }
}
