package com.visionai.parking.domain.rental.inspection.dto;

import java.time.OffsetDateTime;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.visionai.parking.domain.rental.inspection.InspectionItem;
import com.visionai.parking.domain.rental.inspection.ItemCondition;

/**
 * 점검 결과 등록 요청.
 *
 * @param odometerKm  계기판 주행거리
 * @param fuelPercent 연료량(%)
 * @param inspector   점검자
 * @param inspectedAt 점검 시각(비우면 현재)
 * @param lines       항목별 결과
 */
public record InspectionRequest(
        @Min(value = 0, message = "주행거리는 0 이상이어야 한다") int odometerKm,
        @Min(value = 0) @Max(value = 100, message = "연료량은 0~100 사이여야 한다")
        int fuelPercent,
        @NotBlank @Size(max = 40) String inspector,
        OffsetDateTime inspectedAt,
        @NotEmpty(message = "점검 항목이 비어 있다") @Valid List<Line> lines) {

    /**
     * 항목 한 줄.
     *
     * @param item       점검 항목
     * @param condition  상태
     * @param note       메모
     * @param photoCount 첨부 사진 수
     */
    public record Line(@NotNull InspectionItem item, @NotNull ItemCondition condition,
                       @Size(max = 200) String note,
                       @Min(0) int photoCount) {
    }

    public OffsetDateTime inspectedAtOrNow() {
        return inspectedAt != null ? inspectedAt : OffsetDateTime.now();
    }
}
