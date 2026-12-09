package com.visionai.parking.domain.rental.handover.dto;

import java.time.OffsetDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 인수·반납 처리 요청.
 *
 * <p>차량번호를 직접 받는 입구도 열어 둔다. AI 서버가 멈췄을 때 업무까지
 * 멈추면 안 되기 때문이다. 다만 수기 입력은 신뢰도를 1.0 으로 올려 주지 않고,
 * 사람이 입력했다는 사실을 이벤트에 남긴다.</p>
 *
 * @param operator      담당자
 * @param occurredAt    실제 인수·반납 시각(비우면 현재 시각)
 * @param manualPlate   수기 입력 차량번호(사진 없이 진행할 때)
 * @param imagePath     현장 사진 경로
 */
public record HandoverRequest(
        @NotBlank @Size(max = 40) String operator,
        OffsetDateTime occurredAt,
        @Size(max = 20) String manualPlate,
        @Size(max = 200) String imagePath) {

    public OffsetDateTime occurredAtOrNow() {
        return occurredAt != null ? occurredAt : OffsetDateTime.now();
    }

    public boolean manual() {
        return manualPlate != null && !manualPlate.isBlank();
    }
}
