package com.visionai.parking.domain.parking.payment;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 결제 저장소. */
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findBySessionIdOrderByPaidAtDesc(Long sessionId);

    @Query("""
            select coalesce(sum(p.amount), 0) from Payment p
            where p.status = com.visionai.parking.domain.parking.session.PaymentStatus.PAID
              and p.paidAt >= :from and p.paidAt < :to
            """)
    long sumPaidBetween(@Param("from") OffsetDateTime from,
                        @Param("to") OffsetDateTime to);

    /** 수단별 매출. 일일 마감에서 현금 시재와 맞춰 보는 데 쓴다. */
    @Query("""
            select p.method, count(p), coalesce(sum(p.amount), 0) from Payment p
            where p.status = com.visionai.parking.domain.parking.session.PaymentStatus.PAID
              and p.paidAt >= :from and p.paidAt < :to
            group by p.method
            """)
    List<Object[]> summarizeByMethod(@Param("from") OffsetDateTime from,
                                     @Param("to") OffsetDateTime to);
}
