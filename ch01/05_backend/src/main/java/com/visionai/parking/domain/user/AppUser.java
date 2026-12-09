package com.visionai.parking.domain.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.visionai.parking.common.BaseTimeEntity;

/**
 * 시스템 사용자 엔티티. app_user 테이블과 매핑된다.
 *
 * <p>JPA 엔티티는 기본 생성자가 필요하므로 protected 생성자를 둔다.
 * 외부에서는 {@link #of} 정적 메서드로만 만들게 하여, 필수 값이 빠진
 * 객체가 생기지 않도록 막는다.</p>
 */
@Entity
@Table(name = "app_user")
public class AppUser extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id")
    private Long id;

    @Column(name = "login_id", nullable = false, length = 50, unique = true)
    private String loginId;

    @Column(name = "user_name", nullable = false, length = 50)
    private String userName;

    @Column(name = "phone_number", length = 20)
    private String phoneNumber;

    /**
     * PostgreSQL 의 ENUM 타입과 매핑한다. NAMED_ENUM 을 지정하면 Hibernate 가
     * 문자열이 아닌 user_role 타입으로 값을 넘긴다.
     */
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "role", nullable = false, columnDefinition = "user_role")
    private UserRole role;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    protected AppUser() {
    }

    private AppUser(String loginId, String userName, String phoneNumber, UserRole role) {
        this.loginId = loginId;
        this.userName = userName;
        this.phoneNumber = phoneNumber;
        this.role = role;
        this.enabled = true;
    }

    public static AppUser of(String loginId, String userName,
                            String phoneNumber, UserRole role) {
        return new AppUser(loginId, userName, phoneNumber, role);
    }

    public void changeRole(UserRole role) {
        this.role = role;
    }

    public void disable() {
        this.enabled = false;
    }

    public Long getId() {
        return id;
    }

    public String getLoginId() {
        return loginId;
    }

    public String getUserName() {
        return userName;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public UserRole getRole() {
        return role;
    }

    public boolean isEnabled() {
        return enabled;
    }
}
