package com.visionai.parking.domain.occupancy.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

/**
 * AI 서버가 보낸 주차면 한 칸의 판정.
 *
 * <p>{@code plateNumber} 가 null 이어도 {@code state} 는 완전히 유효하다.
 * 이 DTO 의 모양 자체가 "점유 판정과 번호판 인식은 다른 경로"라는 약속을
 * 드러낸다. 번호판을 못 읽었다고 상태를 비워 보내는 일이 없어야 한다.</p>
 *
 * @param slotCode     주차면 번호
 * @param state        FREE / OCCUPIED / UNCERTAIN
 * @param rawIoa       선 침범 조정 전 IoA
 * @param ioa          조정 후 IoA
 * @param straddling   선에 걸친 차량이 있는가
 * @param merged       두 대가 한 덩어리로 탐지됐는가
 * @param detectConf   차량 탐지 신뢰도
 * @param vehicleBox   차량 사각형 [x1,y1,x2,y2]
 * @param plateNumber  결합된 차량번호(없으면 null)
 * @param plateConf    번호판 종합 신뢰도
 */
public record SlotResultRequest(
        @NotBlank String slotCode,
        @NotBlank String state,
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") BigDecimal rawIoa,
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") BigDecimal ioa,
        boolean straddling,
        boolean merged,
        BigDecimal detectConf,
        List<Double> vehicleBox,
        String plateNumber,
        BigDecimal plateConf
) {
}
