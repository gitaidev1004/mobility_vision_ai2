package com.visionai.parking.domain.occupancy.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * AI 서버가 분석을 마치고 업무 서버로 보내는 결과.
 *
 * <p>AI 서버가 업무 DB 를 직접 건드리지 않고 이 요청으로 넘기는 이유는,
 * 상태를 바꿀지 말지가 업무 판단이기 때문이다. 같은 판정이라도 입차 이벤트가
 * 방금 들어왔다면 다르게 처리해야 하고, 그 맥락은 업무 서버만 안다.</p>
 *
 * @param cameraId     카메라 ID. 이것으로 구역과 주차장을 찾는다.
 * @param capturedAt   촬영 시각
 * @param scannedAt    분석 완료 시각
 * @param modelName    쓴 모델 이름. 성능이 갑자기 달라졌을 때 범인을 찾는다.
 * @param conditionTag DAY / NIGHT / SHADOW
 * @param elapsedMs    분석에 걸린 시간
 * @param imagePath    분석 이미지 경로(분쟁 대비 보관)
 * @param slots        면별 판정
 */
public record ScanResultRequest(
        @NotBlank String cameraId,
        @NotNull OffsetDateTime capturedAt,
        @NotNull OffsetDateTime scannedAt,
        @NotBlank String modelName,
        String conditionTag,
        int elapsedMs,
        String imagePath,
        @NotEmpty @Valid List<SlotResultRequest> slots
) {
}
