package com.visionai.parking.domain.rental.verify.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 확인 요청 처리 입력.
 *
 * @param operator 처리한 담당자
 * @param note     판단 근거. 비워 둘 수 없게 한 이유는 아래 설명에 있다.
 */
public record VerificationDecision(
        @NotBlank(message = "담당자 이름은 필수다") @Size(max = 40) String operator,
        @NotBlank(message = "판단 근거를 반드시 적는다") @Size(max = 300) String note) {
}
