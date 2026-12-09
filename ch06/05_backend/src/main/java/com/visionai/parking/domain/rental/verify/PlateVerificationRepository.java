package com.visionai.parking.domain.rental.verify;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PlateVerificationRepository extends JpaRepository<PlateVerification, Long> {

    List<PlateVerification> findByStatusOrderByCreatedAtAsc(VerificationStatus status);

    List<PlateVerification> findByContractIdOrderByCreatedAtDesc(Long contractId);

    boolean existsByContractIdAndStatus(Long contractId, VerificationStatus status);

    long countByStatus(VerificationStatus status);
}
