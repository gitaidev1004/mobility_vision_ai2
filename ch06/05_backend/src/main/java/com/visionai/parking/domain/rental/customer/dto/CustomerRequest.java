package com.visionai.parking.domain.rental.customer.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 고객 등록 요청.
 *
 * @param name            이름
 * @param phone           연락처
 * @param licenseNo       운전면허 번호
 * @param licenseExpireOn 면허 만료일
 */
public record CustomerRequest(
        @NotBlank @Size(max = 40) String name,
        @NotBlank @Size(max = 20) String phone,
        @NotBlank @Size(max = 30) String licenseNo,
        @NotNull LocalDate licenseExpireOn) {
}
