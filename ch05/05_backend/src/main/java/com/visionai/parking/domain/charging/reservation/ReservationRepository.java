package com.visionai.parking.domain.charging.reservation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    /**
     * 겹치는 예약을 찾는다.
     *
     * <p>이 조회는 1차 방어일 뿐이다. 조회와 저장 사이에 다른 트랜잭션이
     * 끼어들면 둘 다 통과한다. 최종 방어는 DB 의 배타 제약이고, 이
     * 조회는 사용자에게 친절한 메시지를 주기 위한 것이다.</p>
     */
    @Query("select r from Reservation r where r.charger.id = :chargerId "
            + "and r.status in (com.visionai.parking.domain.charging"
            + ".reservation.ReservationStatus.RESERVED, "
            + "com.visionai.parking.domain.charging.reservation"
            + ".ReservationStatus.CONFIRMED) "
            + "and r.reservedFrom < :to and :from < r.reservedTo")
    List<Reservation> findOverlapping(@Param("chargerId") Long chargerId,
                                      @Param("from") OffsetDateTime from,
                                      @Param("to") OffsetDateTime to);

    /**
     * 지금 도착 창이 열려 있는 예약. 입차 인식 결과와 대조할 때 쓴다.
     *
     * <p>JPQL 에는 날짜 산술이 없으므로 여유 시간을 뺀 하한을 호출하는
     * 쪽에서 계산해 넘긴다. 네이티브 질의로 내리면 간격 연산을 쓸 수
     * 있지만, 그러면 이 한 줄 때문에 DB 를 바꿀 수 없게 된다.</p>
     *
     * @param windowStart 도착 인정 하한(= 현재 시각 + 여유)
     * @param now         현재 시각
     */
    @Query("select r from Reservation r where r.charger.id = :chargerId "
            + "and r.status in (com.visionai.parking.domain.charging"
            + ".reservation.ReservationStatus.RESERVED, "
            + "com.visionai.parking.domain.charging.reservation"
            + ".ReservationStatus.CONFIRMED) "
            + "and r.reservedFrom <= :windowStart and r.reservedTo >= :now "
            + "order by r.reservedFrom")
    List<Reservation> findArrivable(@Param("chargerId") Long chargerId,
                                    @Param("windowStart") OffsetDateTime windowStart,
                                    @Param("now") OffsetDateTime now);

    List<Reservation> findByChargerIdOrderByReservedFromDesc(Long chargerId);

    List<Reservation> findByVehicleIdOrderByReservedFromDesc(Long vehicleId);

    Optional<Reservation> findFirstByChargerIdAndVehiclePlateNumberAndStatusIn(
            Long chargerId, String plateNumber, List<ReservationStatus> statuses);

    /** 시간이 지나도록 오지 않은 예약. 배치가 주기적으로 훑는다. */
    @Query("select r from Reservation r where r.reservedTo < :now "
            + "and r.status in (com.visionai.parking.domain.charging"
            + ".reservation.ReservationStatus.RESERVED, "
            + "com.visionai.parking.domain.charging.reservation"
            + ".ReservationStatus.CONFIRMED)")
    List<Reservation> findExpired(@Param("now") OffsetDateTime now);
}
