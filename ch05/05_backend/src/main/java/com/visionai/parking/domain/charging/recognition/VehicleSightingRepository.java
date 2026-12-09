package com.visionai.parking.domain.charging.recognition;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface VehicleSightingRepository
        extends JpaRepository<VehicleSighting, Long> {

    /**
     * 구역에서 차량을 마지막으로 본 시각.
     *
     * <p>장기 점유 판정의 두 입력 중 하나다. 다른 하나인 충전 종료 시각과
     * 출처가 완전히 다르다는 점이 이 장의 전제다.</p>
     */
    Optional<VehicleSighting> findFirstByChargerIdOrderBySeenAtDesc(
            Long chargerId);

    List<VehicleSighting> findTop50ByChargerIdOrderBySeenAtDesc(Long chargerId);

    List<VehicleSighting> findByPlateNumberOrderBySeenAtDesc(String plateNumber);

    @Query("select v from VehicleSighting v where v.charger.id = :chargerId "
            + "and v.seenAt between :from and :to order by v.seenAt")
    List<VehicleSighting> findBetween(@Param("chargerId") Long chargerId,
                                      @Param("from") OffsetDateTime from,
                                      @Param("to") OffsetDateTime to);

    /** 확인이 필요한 관측. 미등록·오인식 처리 화면이 쓴다. */
    @Query("select v from VehicleSighting v where v.decision <> "
            + "com.visionai.parking.domain.charging.recognition"
            + ".VehicleSighting$SightingDecision.AUTO "
            + "and v.seenAt >= :since order by v.seenAt desc")
    List<VehicleSighting> findNeedingReview(@Param("since") OffsetDateTime since);
}
