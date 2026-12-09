package com.visionai.parking.domain.user;

/**
 * 사용자 역할. PostgreSQL 의 user_role ENUM 타입과 이름이 일치해야 한다.
 */
public enum UserRole {
    /** 시스템 관리자 */
    ADMIN,
    /** 주차 요원 */
    STAFF,
    /** 입주민 */
    RESIDENT,
    /** 방문객 */
    GUEST
}
