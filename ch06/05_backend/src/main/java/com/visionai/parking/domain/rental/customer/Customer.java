package com.visionai.parking.domain.rental.customer;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.domain.rental.RentalRuleException;

/**
 * 렌터카 고객.
 *
 * <p>면허 만료일을 엔티티가 직접 들고 검사한다. 인수 당일에 면허가 만료된 고객을
 * 거르는 일은 서비스가 아니라 고객 자신이 답할 수 있어야 하는 질문이다.</p>
 */
@Entity
@Table(name = "rental_customer")
public class Customer extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 40)
    private String name;

    @Column(name = "phone", nullable = false, length = 20, unique = true)
    private String phone;

    @Column(name = "license_no", nullable = false, length = 30)
    private String licenseNo;

    @Column(name = "license_expire_on", nullable = false)
    private LocalDate licenseExpireOn;

    protected Customer() {
    }

    public Customer(String name, String phone, String licenseNo,
                    LocalDate licenseExpireOn) {
        this.name = name;
        this.phone = normalizePhone(phone);
        this.licenseNo = licenseNo;
        this.licenseExpireOn = licenseExpireOn;
    }

    /** 전화번호에서 기호를 떼어 저장한다. 하이픈 유무로 중복 고객이 생기는 일을 막는다. */
    private static String normalizePhone(String raw) {
        String digits = raw == null ? "" : raw.replaceAll("[^0-9]", "");
        if (digits.length() < 9) {
            throw new RentalRuleException("INVALID_REQUEST", "전화번호가 올바르지 않다: " + raw);
        }
        return digits;
    }

    /** 인수일에 면허가 유효한가. */
    public boolean licenseValidOn(LocalDate date) {
        return !licenseExpireOn.isBefore(date);
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getPhone() {
        return phone;
    }

    public String getLicenseNo() {
        return licenseNo;
    }

    public LocalDate getLicenseExpireOn() {
        return licenseExpireOn;
    }

    /** 화면에 찍을 가린 전화번호. 사진·개인정보 보호 규칙과 짝을 이룬다. */
    public String maskedPhone() {
        if (phone.length() < 8) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
}
