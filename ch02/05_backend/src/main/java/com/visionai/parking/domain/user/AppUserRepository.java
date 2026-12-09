package com.visionai.parking.domain.user;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 사용자 저장소.
 *
 * <p>인터페이스만 선언하면 Spring Data JPA 가 구현체를 자동으로 만들어 준다.
 * 메서드 이름이 곧 질의문이 되므로, 이름 규칙을 지키는 것이 중요하다.</p>
 */
public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    /** 로그인 아이디로 사용자를 찾는다. */
    Optional<AppUser> findByLoginId(String loginId);

    /** 로그인 아이디 중복 여부를 확인한다. */
    boolean existsByLoginId(String loginId);

    /** 역할별 사용자 목록을 이름 순으로 가져온다. */
    List<AppUser> findByRoleOrderByUserNameAsc(UserRole role);
}
