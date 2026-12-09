package com.visionai.parking.domain.parking.fee;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** 요금 정책 저장소. */
public interface FeePolicyRepository extends JpaRepository<FeePolicyEntity, Long> {

    /** 주차장의 활성 정책. 부분 유일 인덱스 덕분에 많아야 한 건이다. */
    Optional<FeePolicyEntity> findByLotIdAndActiveTrue(Long lotId);

    List<FeePolicyEntity> findByLotIdOrderByIdDesc(Long lotId);
}
