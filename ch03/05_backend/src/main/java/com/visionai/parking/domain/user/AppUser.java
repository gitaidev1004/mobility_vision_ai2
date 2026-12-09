package com.visionai.parking.domain.user;

import com.visionai.parking.common.BaseTimeEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 시스템 사용자 계정.
 *
 * <p>입주민에게는 세대 번호가 붙고, 관리사무소 계정에는 붙지 않는다.
 * 세대 번호를 계정에 직접 들고 있는 이유는 권한 검사 때문이다. 토큰 하나로
 * '누가, 어느 세대 사람인가'를 알 수 있어야 요청마다 세대 테이블을 다시
 * 뒤지지 않는다.</p>
 */
@Entity
@Table(name = "app_user")
public class AppUser extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id")
    private Long id;

    @Column(name = "login_id", nullable = false, length = 50)
    private String loginId;

    /** BCrypt 해시. 평문은 어디에도 남기지 않는다. */
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "user_name", nullable = false, length = 50)
    private String userName;

    @Column(name = "phone_number", length = 20)
    private String phoneNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private UserRole role = UserRole.RESIDENT;

    /** 입주민이면 자기 세대, 관리사무소 계정이면 null */
    @Column(name = "household_id")
    private Long householdId;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    protected AppUser() {
    }

    public static AppUser of(String loginId, String passwordHash, String userName,
                             UserRole role, Long householdId) {
        AppUser user = new AppUser();
        user.loginId = loginId;
        user.passwordHash = passwordHash;
        user.userName = userName;
        user.role = role;
        user.householdId = householdId;
        return user;
    }

    public void changePassword(String newHash) {
        this.passwordHash = newHash;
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

    public String getPasswordHash() {
        return passwordHash;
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

    public Long getHouseholdId() {
        return householdId;
    }

    public boolean isEnabled() {
        return enabled;
    }
}
