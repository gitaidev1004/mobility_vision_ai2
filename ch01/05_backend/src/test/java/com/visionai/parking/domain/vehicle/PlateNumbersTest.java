package com.visionai.parking.domain.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

/**
 * 차량번호 정규화·검증 규칙 테스트.
 *
 * <p>AI 서버(파이썬)와 업무 서버(자바)가 같은 결과를 내는지 확인하는 것이
 * 이 테스트의 목적이다. 양쪽 규칙이 어긋나면 "AI는 찾았는데 업무 서버는
 * 못 찾는" 황당한 버그가 생긴다.</p>
 */
class PlateNumbersTest {

    @DisplayName("OCR 결과를 표준 형식으로 정규화한다")
    @ParameterizedTest(name = "[{index}] {0} -> {1}")
    @CsvSource({
            "'12가3456', '12가3456'",
            "' 12 가 3456 ', '12가3456'",
            "'12-가-3456', '12가3456'",
            "'12가34S6', '12가3456'",
            "'I2가3456', '12가3456'",
            "'서울12가3456', '서울12가3456'",
            "'123가4567', '123가4567'",
    })
    void normalize(String raw, String expected) {
        assertThat(PlateNumbers.normalize(raw)).isEqualTo(expected);
    }

    @DisplayName("표준 형식만 유효한 차량번호로 인정한다")
    @ParameterizedTest(name = "[{index}] {0} -> {1}")
    @CsvSource({
            "'12가3456', true",
            "'123가4567', true",
            "'서울12가3456', true",
            "'12가345', false",
            "'1234567', false",
            "'가나다라마', false",
    })
    void isValid(String plateNumber, boolean expected) {
        assertThat(PlateNumbers.isValid(plateNumber)).isEqualTo(expected);
    }

    @Test
    @DisplayName("지역명이 있어도 같은 차량으로 비교한다")
    void isSame() {
        assertThat(PlateNumbers.isSame("서울12가3456", "12가3456")).isTrue();
        assertThat(PlateNumbers.isSame("12가3456", " 12-가-3456 ")).isTrue();
        assertThat(PlateNumbers.isSame("12가3456", "12나3456")).isFalse();
        assertThat(PlateNumbers.isSame("", "12가3456")).isFalse();
    }

    @Test
    @DisplayName("용도 문자로 사용 구분을 추정한다")
    void usageFromPlateNumber() {
        assertThat(VehicleUsage.fromPlateNumber("12가3456"))
                .isEqualTo(VehicleUsage.PRIVATE);
        assertThat(VehicleUsage.fromPlateNumber("56바1234"))
                .isEqualTo(VehicleUsage.COMMERCIAL);
        assertThat(VehicleUsage.fromPlateNumber("78허5678"))
                .isEqualTo(VehicleUsage.RENTAL);
        assertThat(VehicleUsage.fromPlateNumber("1234567"))
                .isEqualTo(VehicleUsage.UNKNOWN);
    }
}
