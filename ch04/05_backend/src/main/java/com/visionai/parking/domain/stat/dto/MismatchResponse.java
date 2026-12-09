package com.visionai.parking.domain.stat.dto;

import java.time.OffsetDateTime;

/**
 * 불일치 한 건.
 *
 * @param mismatchId  기록 번호
 * @param slotBased   면 상태로 센 점유 대수
 * @param eventBased  입출차 기록으로 센 재차 대수
 * @param delta       slotBased - eventBased
 * @param cause       UNREAD_ENTRY / OUTSIDE_SLOT / SCAN_DELAY / UNKNOWN
 * @param causeLabel  운영자에게 보여 줄 설명
 * @param resolved    처리 완료 여부
 * @param detectedAt  검출 시각
 */
public record MismatchResponse(
        Long mismatchId,
        int slotBased,
        int eventBased,
        int delta,
        String cause,
        String causeLabel,
        boolean resolved,
        OffsetDateTime detectedAt
) {
}
