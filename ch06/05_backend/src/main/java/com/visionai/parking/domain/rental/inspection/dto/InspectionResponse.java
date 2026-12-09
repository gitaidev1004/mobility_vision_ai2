package com.visionai.parking.domain.rental.inspection.dto;

import java.time.OffsetDateTime;
import java.util.List;

import com.visionai.parking.domain.rental.inspection.InspectionRecord;

/**
 * 점검 결과 응답.
 *
 * @param id           점검 기록 식별자
 * @param contractNo   계약 번호
 * @param handoverType 인수·반납 구분
 * @param odometerKm   주행거리
 * @param fuelPercent  연료량
 * @param inspector    점검자
 * @param inspectedAt  점검 시각
 * @param damagedCount 손상으로 기록된 항목 수
 * @param complete     외관 항목이 모두 채워졌는가
 * @param lines        항목별 결과
 */
public record InspectionResponse(Long id, String contractNo, String handoverType,
                                 int odometerKm, int fuelPercent, String inspector,
                                 OffsetDateTime inspectedAt, long damagedCount,
                                 boolean complete, List<LineView> lines) {

    /**
     * 항목 한 줄의 표시 모양.
     *
     * @param item       항목 이름
     * @param itemLabel  한글 항목명
     * @param condition  상태
     * @param conditionLabel 한글 상태
     * @param note       메모
     * @param photoCount 사진 수
     * @param photoOk    사진 의무를 지켰는가
     */
    public record LineView(String item, String itemLabel, String condition,
                           String conditionLabel, String note, int photoCount,
                           boolean photoOk) {
    }

    public static InspectionResponse of(InspectionRecord record) {
        var snapshot = record.toSnapshot();
        List<LineView> lines = record.getLines().stream()
                .map(line -> new LineView(line.getItem().name(), line.getItem().label(),
                        line.getCondition().name(), line.getCondition().label(),
                        line.getNote(), line.getPhotoCount(),
                        !(line.getItem().photoRequired() && line.getCondition().damaged())
                                || line.getPhotoCount() > 0))
                .toList();
        return new InspectionResponse(record.getId(),
                record.getContract().getContractNo(), record.getHandoverType().name(),
                record.getOdometerKm(), record.getFuelPercent(), record.getInspector(),
                record.getInspectedAt(), snapshot.damagedCount(),
                snapshot.exteriorComplete(), lines);
    }
}
