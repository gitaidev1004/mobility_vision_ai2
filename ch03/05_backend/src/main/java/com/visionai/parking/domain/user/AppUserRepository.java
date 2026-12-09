package com.visionai.parking.domain.user;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByLoginId(String loginId);

    boolean existsByLoginId(String loginId);

    List<AppUser> findByHouseholdId(Long householdId);

    List<AppUser> findByRole(UserRole role);
}
