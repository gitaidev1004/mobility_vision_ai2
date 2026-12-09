package com.visionai.parking.security;

import java.util.Collection;
import java.util.List;

import com.visionai.parking.domain.user.AppUser;
import com.visionai.parking.domain.user.UserRole;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * 인증된 사용자 정보.
 *
 * <p>스프링이 기본으로 주는 {@code User} 대신 이 클래스를 쓰는 이유는
 * 세대 번호 때문이다. 세대 번호가 인증 객체에 실려 있지 않으면, 권한
 * 검사가 필요한 모든 자리에서 사용자 테이블을 다시 읽어야 한다.</p>
 *
 * @param userId      사용자 번호
 * @param loginId     로그인 아이디
 * @param passwordHash BCrypt 해시(로그인 처리에만 쓰고 응답에는 싣지 않는다)
 * @param role        역할
 * @param householdId 입주민이면 세대 번호, 아니면 null
 * @param enabled     사용 가능한 계정인가
 */
public record AppUserDetails(Long userId, String loginId, String passwordHash,
                             UserRole role, Long householdId, boolean enabled)
        implements UserDetails {

    public static AppUserDetails from(AppUser user) {
        return new AppUserDetails(user.getId(), user.getLoginId(),
                user.getPasswordHash(), user.getRole(), user.getHouseholdId(),
                user.isEnabled());
    }

    /** 토큰에서 바로 만들 때 쓴다. 비밀번호 해시는 필요 없다. */
    public static AppUserDetails ofToken(Long userId, String loginId, UserRole role,
                                         Long householdId) {
        return new AppUserDetails(userId, loginId, "", role, householdId, true);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(role.authority()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return loginId;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public boolean isAccountNonExpired() {
        return enabled;
    }

    @Override
    public boolean isAccountNonLocked() {
        return enabled;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return enabled;
    }

    /** 관리사무소 쪽 계정인가. */
    public boolean isStaff() {
        return role == UserRole.STAFF || role == UserRole.ADMIN;
    }
}
