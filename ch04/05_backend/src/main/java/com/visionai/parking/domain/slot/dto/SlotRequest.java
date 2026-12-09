package com.visionai.parking.domain.slot.dto;

import com.visionai.parking.domain.slot.SlotType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 주차면 등록 요청.
 *
 * @param zoneId       소속 구역
 * @param slotCode     주차면 번호. 주차장 안에서 유일해야 한다.
 * @param slotType     일반·장애인·전기차
 * @param polygon      화면 좌표 다각형. 최소 세 점.
 * @param displayOrder 배치도에서의 순서
 */
public record SlotRequest(
        @NotNull Long zoneId,
        @NotBlank @Size(max = 20) String slotCode,
        @NotNull SlotType slotType,
        @NotNull @Size(min = 3, message = "주차면은 세 점 이상이어야 합니다")
        List<List<Double>> polygon,
        int displayOrder
) {
}
