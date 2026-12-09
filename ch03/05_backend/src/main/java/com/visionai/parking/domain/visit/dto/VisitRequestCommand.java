package com.visionai.parking.domain.visit.dto;

import java.time.OffsetDateTime;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 방문 예약 신청 요청.
 *
 * <p>{@code householdId} 를 받기는 하지만 입주민 요청에서는 무시한다.
 * 서비스가 토큰의 세대 번호로 덮어쓴다. 필드를 아예 빼지 않은 이유는
 * 관리사무소가 전화를 받고 대신 예약을 걸어 주는 기능이 꼭 필요하기
 * 때문이다. 어르신 세대가 많은 단지에서는 이 경로가 주된 예약 수단이다.</p>
 *
 * @param householdId  관리사무소가 대신 예약할 때만 쓴다
 * @param plateNumber  방문 차량번호
 * @param visitorName  방문자 이름(선택)
 * @param purpose      방문 목적(선택)
 * @param visitFrom    방문 시작 예정
 * @param visitTo      방문 종료 예정
 */
public record VisitRequestCommand(
        Long householdId,
        @NotBlank(message = "차량번호를 입력해 주세요")
        @Size(max = 20) String plateNumber,
        @Size(max = 50) String visitorName,
        @Size(max = 100) String purpose,
        @NotNull(message = "방문 시작 시각을 입력해 주세요")
        @Future(message = "방문 시작 시각은 현재보다 뒤여야 합니다")
        OffsetDateTime visitFrom,
        @NotNull(message = "방문 종료 시각을 입력해 주세요")
        OffsetDateTime visitTo) {
}
