package com.visionai.parking.domain.rental.confirm;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 차량 인수·반납 확인서 데이터.
 *
 * <p>종이 확인서에 찍히는 값을 그대로 담는다. 화면에서 PDF 로 만들든 메일로
 * 보내든, 내용은 이 한 덩어리에서 나온다. 확인서를 만드는 시점에 값을 다시
 * 계산하지 않는 것이 중요하다. 계산을 두 번 하면 화면에 보인 값과 서명한 값이
 * 달라질 수 있다.</p>
 *
 * @param contractNo     계약 번호
 * @param customerName   고객 이름
 * @param plateNumber    차량번호
 * @param modelName      차종
 * @param rentFrom       대여 시작
 * @param rentTo         대여 종료
 * @param pickedUpAt     인수 시각
 * @param returnedAt     반납 시각
 * @param pickupOdometer 인수 주행거리
 * @param returnOdometer 반납 주행거리
 * @param drivenKm       주행 거리
 * @param pickupFuel     인수 연료량
 * @param returnFuel     반납 연료량
 * @param overdueMinutes 연체 분
 * @param newDamages     신규 손상 목록
 * @param notices        담당자 확인 사항
 * @param issuedAt       발행 시각
 */
public record HandoverConfirmation(String contractNo, String customerName,
                                   String plateNumber, String modelName,
                                   OffsetDateTime rentFrom, OffsetDateTime rentTo,
                                   OffsetDateTime pickedUpAt, OffsetDateTime returnedAt,
                                   int pickupOdometer, int returnOdometer, int drivenKm,
                                   int pickupFuel, int returnFuel, long overdueMinutes,
                                   List<String> newDamages, List<String> notices,
                                   OffsetDateTime issuedAt) {

    /** 고객 서명을 받아야 하는 확인서인가. 신규 손상이나 연체가 있으면 반드시 받는다. */
    public boolean signatureRequired() {
        return !newDamages.isEmpty() || overdueMinutes > 0;
    }
}
