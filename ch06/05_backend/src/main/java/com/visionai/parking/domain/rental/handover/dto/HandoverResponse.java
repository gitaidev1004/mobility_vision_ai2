package com.visionai.parking.domain.rental.handover.dto;

import java.time.OffsetDateTime;
import java.util.List;

import com.visionai.parking.domain.rental.handover.HandoverEvent;

/**
 * 인수·반납 처리 결과.
 *
 * <p>화면이 네 가지 판정에 따라 완전히 다르게 움직여야 하므로, 판정과 다음
 * 행동을 분리해 돌려준다. 화면이 판정 문자열을 보고 분기 로직을 다시 짜게
 * 만들면, 규칙이 바뀔 때마다 화면도 함께 고쳐야 한다.</p>
 *
 * @param contractNo      계약 번호
 * @param handoverType    PICKUP / RETURN
 * @param status          처리 뒤 계약 상태
 * @param verdict         번호 비교 판정
 * @param reservedPlate   예약 번호
 * @param recognizedPlate 인식 번호
 * @param detectConfidence 탐지 신뢰도
 * @param ocrConfidence   인식 신뢰도
 * @param diffs           자리별 차이
 * @param occurredAt      처리 시각
 * @param nextAction      화면이 해야 할 다음 행동
 * @param message         담당자에게 보여 줄 문장
 * @param verificationId  확인 요청이 생겼다면 그 식별자
 */
public record HandoverResponse(String contractNo, String handoverType, String status,
                               String verdict, String reservedPlate,
                               String recognizedPlate, double detectConfidence,
                               double ocrConfidence, List<String> diffs,
                               OffsetDateTime occurredAt, String nextAction,
                               String message, Long verificationId) {

    /** 화면이 따를 다음 행동 */
    public static final String PROCEED = "PROCEED";       // 인수·반납 완료, 다음 화면으로
    public static final String REVIEW = "REVIEW";         // 확인 요청 화면으로
    public static final String BLOCK = "BLOCK";           // 중단, 차량 재확인
    public static final String RETAKE = "RETAKE";         // 재촬영

    public static HandoverResponse proceeded(HandoverEvent event, String message) {
        return new HandoverResponse(event.getContract().getContractNo(),
                event.getHandoverType().name(), event.getContract().getStatus().name(),
                event.getMatchVerdict().name(), event.getContract().getReservedPlate(),
                event.getRecognizedPlate(), event.getDetectConfidence(),
                event.getOcrConfidence(), List.of(), event.getOccurredAt(),
                PROCEED, message, null);
    }
}
