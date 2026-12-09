package com.visionai.parking.domain.vehicle.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.visionai.parking.domain.vehicle.VehicleUsage;

/**
 * 차량 등록·수정 요청 DTO.
 *
 * <p>엔티티를 그대로 요청 타입으로 쓰면, 클라이언트가 보낸 값으로 식별자나
 * 생성 시각까지 덮어쓸 위험이 있다. 요청 전용 DTO를 두면 받을 값만 명확히
 * 제한할 수 있다.</p>
 *
 * @param plateNumber 차량번호(정규화 전 입력값 허용)
 * @param ownerName   소유자 이름
 * @param ownerLoginId 소유자 로그인 아이디(선택)
 * @param usageType   사용 구분(생략하면 번호판으로 추정)
 * @param modelName   차종
 * @param color       색상
 * @param memo        비고
 */
public record VehicleRequest(

        @NotBlank(message = "차량번호는 필수입니다.")
        @Size(max = 20, message = "차량번호는 20자를 넘을 수 없습니다.")
        String plateNumber,

        @Size(max = 50, message = "소유자 이름은 50자를 넘을 수 없습니다.")
        String ownerName,

        @Size(max = 50)
        String ownerLoginId,

        VehicleUsage usageType,

        @Size(max = 50)
        String modelName,

        @Size(max = 20)
        String color,

        @Pattern(regexp = "^.{0,200}$", message = "비고는 200자를 넘을 수 없습니다.")
        String memo
) {
}
