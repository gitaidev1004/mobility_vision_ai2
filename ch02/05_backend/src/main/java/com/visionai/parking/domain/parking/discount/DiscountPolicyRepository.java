package com.visionai.parking.domain.parking.discount;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** 할인 정책 저장소. */
public interface DiscountPolicyRepository extends JpaRepository<DiscountPolicy, Long> {

    Optional<DiscountPolicy> findByLotIdAndDiscountCode(Long lotId, String code);

    List<DiscountPolicy> findByLotIdOrderByDiscountCode(Long lotId);

    List<DiscountPolicy> findByLotIdAndDiscountCodeInAndActiveTrue(
            Long lotId, List<String> codes);
}
