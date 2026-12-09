package com.visionai.parking.domain.rental.contract.dto;

import java.time.OffsetDateTime;

import com.visionai.parking.domain.rental.contract.RentalContract;

/**
 * 계약 응답.
 *
 * @param id             계약 식별자
 * @param contractNo     계약 번호
 * @param plateNumber    예약 차량번호
 * @param modelName      차종
 * @param customerName   고객 이름
 * @param rentFrom       대여 시작
 * @param rentTo         대여 종료
 * @param pickedUpAt     실제 인수 시각
 * @param returnedAt     실제 반납 시각
 * @param status         계약 상태
 * @param statusLabel    한글 상태
 * @param overdue        연체 여부
 * @param plannedMinutes 약정 대여 시간(분)
 * @param usedMinutes    실제 대여 시간(분, 반납 전이면 -1)
 */
public record ContractResponse(Long id, String contractNo, String plateNumber,
                               String modelName, String customerName,
                               OffsetDateTime rentFrom, OffsetDateTime rentTo,
                               OffsetDateTime pickedUpAt, OffsetDateTime returnedAt,
                               String status, String statusLabel, boolean overdue,
                               long plannedMinutes, long usedMinutes) {

    public static ContractResponse of(RentalContract contract) {
        return new ContractResponse(contract.getId(), contract.getContractNo(),
                contract.getReservedPlate(), contract.getVehicle().getModelName(),
                contract.getCustomer().getName(), contract.getRentFrom(),
                contract.getRentTo(), contract.getPickedUpAt(), contract.getReturnedAt(),
                contract.getStatus().name(), contract.getStatus().label(),
                contract.overdue(OffsetDateTime.now()),
                contract.timeline().plannedMinutes(), contract.timeline().usedMinutes());
    }
}
