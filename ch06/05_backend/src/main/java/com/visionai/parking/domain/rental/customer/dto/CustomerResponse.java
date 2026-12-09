package com.visionai.parking.domain.rental.customer.dto;

import java.time.LocalDate;

import com.visionai.parking.domain.rental.customer.Customer;

/**
 * 고객 응답. 전화번호는 가려서 내보낸다.
 *
 * @param id              고객 식별자
 * @param name            이름
 * @param maskedPhone     가린 연락처
 * @param licenseExpireOn 면허 만료일
 * @param licenseValid    오늘 기준 유효 여부
 */
public record CustomerResponse(Long id, String name, String maskedPhone,
                               LocalDate licenseExpireOn, boolean licenseValid) {

    public static CustomerResponse of(Customer customer) {
        return new CustomerResponse(customer.getId(), customer.getName(),
                customer.maskedPhone(), customer.getLicenseExpireOn(),
                customer.licenseValidOn(LocalDate.now()));
    }
}
