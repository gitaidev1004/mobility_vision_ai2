package com.visionai.parking.domain.vehicle;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 차량 저장소.
 */
public interface VehicleRepository extends JpaRepository<Vehicle, Long> {

    /** 정규화된 차량번호로 차량을 찾는다. */
    Optional<Vehicle> findByPlateNumber(String plateNumber);

    /** 차량번호 중복 여부를 확인한다. */
    boolean existsByPlateNumber(String plateNumber);

    /** 차량번호 일부로 검색한다(부분 일치). */
    Page<Vehicle> findByPlateNumberContaining(String keyword, Pageable pageable);

    /**
     * 소유자까지 한 번에 가져오는 목록 조회.
     *
     * <p>fetch join 을 쓰면 차량과 소유자를 한 번의 질의로 가져와 N+1 문제를
     * 피할 수 있다. 목록 화면처럼 소유자 이름을 함께 보여 줄 때 사용한다.</p>
     */
    @Query("""
            select v from Vehicle v
            left join fetch v.owner
            where (:keyword is null or v.plateNumber like %:keyword%)
            order by v.createdAt desc
            """)
    java.util.List<Vehicle> searchWithOwner(@Param("keyword") String keyword);

    /** 사용 구분별 등록 대수를 센다. */
    long countByUsageType(VehicleUsage usageType);
}
