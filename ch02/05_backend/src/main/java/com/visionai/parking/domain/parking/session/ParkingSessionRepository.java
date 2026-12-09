package com.visionai.parking.domain.parking.session;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 주차 세션 저장소.
 */
public interface ParkingSessionRepository extends JpaRepository<ParkingSession, Long> {

    /**
     * 열려 있는 세션을 차량번호로 찾는다. 출차 처리의 출발점이다.
     *
     * <p>데이터베이스의 부분 유일 인덱스 덕분에 결과는 많아야 한 건이다.
     * 그 보장이 없으면 여기서 List 를 받아 '가장 최근 것'을 고르는 코드를
     * 써야 하고, 그 선택이 맞는지 아무도 장담할 수 없다.</p>
     */
    Optional<ParkingSession> findByLotIdAndPlateNumberAndStatus(
            Long lotId, String plateNumber, SessionStatus status);

    /** 중복 입차를 미리 걸러 내기 위한 존재 확인. */
    boolean existsByLotIdAndPlateNumberAndStatus(
            Long lotId, String plateNumber, SessionStatus status);

    /** 현재 주차 중인 차량 목록. 대시보드의 '현재 주차'에 쓴다. */
    List<ParkingSession> findByLotIdAndStatusOrderByEntryAtDesc(
            Long lotId, SessionStatus status);

    long countByLotIdAndStatus(Long lotId, SessionStatus status);

    /** 차량번호로 주차 이력을 찾는다. */
    List<ParkingSession> findByPlateNumberOrderByEntryAtDesc(
            String plateNumber, Pageable pageable);

    /**
     * 미정산 내역. 부분 인덱스 idx_session_unpaid 와 조건이 정확히 일치한다.
     *
     * <p>조건을 하나라도 바꾸면 인덱스를 타지 못한다. 예를 들어
     * {@code paymentStatus <> 'PAID'} 로 쓰면 EXEMPTED 와 FAILED 까지 들어와
     * 전체 테이블을 훑게 된다.</p>
     */
    @Query("""
            select s from ParkingSession s
            where s.lot.id = :lotId
              and s.status = com.visionai.parking.domain.parking.session.SessionStatus.CLOSED
              and s.paymentStatus = com.visionai.parking.domain.parking.session.PaymentStatus.UNPAID
            order by s.exitAt desc
            """)
    List<ParkingSession> findUnpaid(@Param("lotId") Long lotId);

    @Query("""
            select coalesce(sum(s.finalAmount), 0) from ParkingSession s
            where s.lot.id = :lotId
              and s.status = com.visionai.parking.domain.parking.session.SessionStatus.CLOSED
              and s.exitAt >= :from and s.exitAt < :to
            """)
    long sumRevenueBetween(@Param("lotId") Long lotId,
                           @Param("from") OffsetDateTime from,
                           @Param("to") OffsetDateTime to);

    @Query("""
            select count(s) from ParkingSession s
            where s.lot.id = :lotId
              and s.status = com.visionai.parking.domain.parking.session.SessionStatus.CLOSED
              and s.paymentStatus = com.visionai.parking.domain.parking.session.PaymentStatus.UNPAID
            """)
    long countUnpaid(@Param("lotId") Long lotId);

    /** 최근 입·출차 이벤트. 대시보드 목록에 쓴다. */
    @Query("""
            select s from ParkingSession s
            where s.lot.id = :lotId
            order by coalesce(s.exitAt, s.entryAt) desc
            """)
    List<ParkingSession> findRecent(@Param("lotId") Long lotId, Pageable pageable);
}
