package com.visionai.parking.domain.occupancy.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 스캔 결과를 받아 처리한 뒤 돌려주는 요약.
 *
 * <p>{@code changedSlots} 가 비어 있는 것이 정상이다. 2초마다 들어오는
 * 스캔 대부분은 아무것도 바꾸지 않는다. 오히려 매번 뭔가 바뀐다면
 * 히스테리시스가 동작하지 않는다는 신호다.</p>
 *
 * @param scanId        저장된 스캔 번호
 * @param cameraId      카메라 ID
 * @param slotCount     판정한 면 수
 * @param occupied      점유로 확정된 면 수
 * @param free          공실로 확정된 면 수
 * @param uncertain     보류 면 수
 * @param changedSlots  이번 스캔으로 확정 상태가 바뀐 면 번호
 * @param lagSeconds    촬영에서 처리까지 걸린 시간(초)
 * @param processedAt   처리 시각
 */
public record ScanAcceptedResponse(
        Long scanId,
        String cameraId,
        int slotCount,
        int occupied,
        int free,
        int uncertain,
        List<String> changedSlots,
        long lagSeconds,
        OffsetDateTime processedAt
) {
}
