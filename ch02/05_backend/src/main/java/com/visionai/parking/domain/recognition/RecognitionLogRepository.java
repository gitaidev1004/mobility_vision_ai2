package com.visionai.parking.domain.recognition;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** AI 인식 로그 저장소. */
public interface RecognitionLogRepository extends JpaRepository<RecognitionLog, Long> {

    List<RecognitionLog> findByPlateNumberOrderByRecognizedAtDesc(
            String plateNumber, Pageable pageable);

    /** 확인이 필요한 건만 본다. 부분 인덱스 idx_log_decision 을 탄다. */
    @Query("""
            select l from RecognitionLog l
            where l.lotId = :lotId and l.decision <> com.visionai.parking.domain.recognition.DecisionCode.AUTO
            order by l.recognizedAt desc
            """)
    List<RecognitionLog> findNeedsReview(@Param("lotId") Long lotId,
                                         Pageable pageable);

    @Query("""
            select l.decision, count(l) from RecognitionLog l
            where l.lotId = :lotId and l.recognizedAt >= :from
            group by l.decision
            """)
    List<Object[]> countByDecisionSince(@Param("lotId") Long lotId,
                                        @Param("from") OffsetDateTime from);

    @Query("""
            select function('date_trunc', 'hour', l.recognizedAt), count(l)
            from RecognitionLog l
            where l.lotId = :lotId and l.eventType = 'ENTRY'
              and l.recognizedAt >= :from
            group by function('date_trunc', 'hour', l.recognizedAt)
            order by 1
            """)
    List<Object[]> countEntriesByHour(@Param("lotId") Long lotId,
                                      @Param("from") OffsetDateTime from);
}
