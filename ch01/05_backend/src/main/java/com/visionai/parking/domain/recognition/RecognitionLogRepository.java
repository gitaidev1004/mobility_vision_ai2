package com.visionai.parking.domain.recognition;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * AI 인식 로그 저장소.
 */
public interface RecognitionLogRepository extends JpaRepository<RecognitionLog, Long> {

    /** 특정 차량번호의 최근 인식 이력을 가져온다. */
    List<RecognitionLog> findTop10ByPlateNumberOrderByRecognizedAtDesc(
            String plateNumber);

    /** 확인이 필요한 건만 최신순으로 가져온다. */
    List<RecognitionLog> findByDecisionNotOrderByRecognizedAtDesc(
            DecisionCode decision);

    /** 기간별 인식 건수를 센다. 일일 리포트에 사용한다. */
    long countByRecognizedAtBetween(OffsetDateTime from, OffsetDateTime to);

    /** 처리 구분별 건수를 센다. */
    long countByDecision(DecisionCode decision);
}
