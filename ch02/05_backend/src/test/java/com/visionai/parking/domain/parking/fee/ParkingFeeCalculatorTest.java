package com.visionai.parking.domain.parking.fee;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 요금 계산기 단위 테스트.
 *
 * <p>스프링 컨텍스트를 띄우지 않는다. 계산기가 순수 자바이기 때문에
 * {@code @SpringBootTest} 없이 바로 호출할 수 있고, 전체가 1초 안에 끝난다.
 * 요금 규칙은 자주 바뀌므로 이 속도가 중요하다.</p>
 */
@DisplayName("주차 요금 계산기")
class ParkingFeeCalculatorTest {

    private static final FeePolicy POLICY = FeePolicy.standard();
    private static final OffsetDateTime ENTRY =
            OffsetDateTime.of(2026, 3, 14, 9, 0, 0, 0, ZoneOffset.ofHours(9));

    private static long feeAfterSeconds(long seconds) {
        return ParkingFeeCalculator
                .calculate(ENTRY, ENTRY.plusSeconds(seconds), POLICY)
                .finalAmount();
    }

    @Nested
    @DisplayName("분 단위 환산")
    class MinuteConversion {

        @Test
        @DisplayName("초가 남으면 1분을 올린다")
        void 초를_올린다() {
            assertThat(ParkingFeeCalculator.minutesBetween(
                    ENTRY, ENTRY.plusSeconds(601))).isEqualTo(11);
        }

        @Test
        @DisplayName("정확히 나누어떨어지면 올리지 않는다")
        void 정각은_그대로() {
            assertThat(ParkingFeeCalculator.minutesBetween(
                    ENTRY, ENTRY.plusSeconds(600))).isEqualTo(10);
        }

        @Test
        @DisplayName("출차가 입차보다 빠르면 0분으로 본다")
        void 역전된_시각은_0분() {
            assertThat(ParkingFeeCalculator.minutesBetween(
                    ENTRY, ENTRY.minusMinutes(10))).isZero();
        }

        @Test
        @DisplayName("시간대가 달라도 실제 간격으로 계산한다")
        void 시간대가_달라도_같은_간격() {
            OffsetDateTime exitUtc = ENTRY.plusHours(2)
                    .withOffsetSameInstant(ZoneOffset.UTC);
            assertThat(ParkingFeeCalculator.minutesBetween(ENTRY, exitUtc))
                    .isEqualTo(120);
        }
    }

    @Nested
    @DisplayName("기본 요금과 추가 요금")
    class BasicFee {

        @ParameterizedTest(name = "{0}분 주차 → {1}원")
        @CsvSource({
                "9, 0",        // 무료 시간 이내
                "10, 0",       // 무료 시간 정각
                "11, 1000",    // 무료 시간을 1분 넘김
                "40, 1000",    // 무료 10분 + 기본 30분
                "41, 1500",    // 기본 시간을 1분 넘김
                "50, 1500",    // 추가 단위 정각
                "51, 2000",    // 추가 단위를 1분 넘김
                "120, 5000",
        })
        void 경계값마다_금액이_맞는다(long minutes, long expected) {
            assertThat(feeAfterSeconds(minutes * 60)).isEqualTo(expected);
        }
    }

    @Nested
    @DisplayName("일 상한")
    class DailyCap {

        @Test
        @DisplayName("24시간 이내에서는 상한을 넘지 않는다")
        void 하루_상한() {
            assertThat(feeAfterSeconds(24 * 3600)).isEqualTo(20_000);
        }

        @Test
        @DisplayName("이틀을 세우면 상한이 두 번 적용된다")
        void 이틀_상한() {
            assertThat(feeAfterSeconds(48 * 3600)).isEqualTo(40_000);
        }

        @Test
        @DisplayName("하루를 넘긴 나머지는 실제 사용분만 계산한다")
        void 나머지_시간은_실비() {
            // 25시간 = 24시간(20,000원) + 50분(2,000원)
            assertThat(feeAfterSeconds(25 * 3600)).isEqualTo(22_000);
        }

        @Test
        @DisplayName("하루별 내역을 순서대로 돌려준다")
        void 하루별_내역() {
            FeeBreakdown breakdown = ParkingFeeCalculator
                    .calculate(ENTRY, ENTRY.plusHours(49), POLICY);
            assertThat(ParkingFeeCalculator.dailyAmounts(
                    breakdown.chargeableMinutes(), POLICY))
                    .containsExactly(20_000L, 20_000L, 2_000L);
        }
    }

    @Nested
    @DisplayName("할인과 정기권")
    class DiscountAndPass {

        private FeeBreakdown twoHoursWith(AppliedDiscount... discounts) {
            return ParkingFeeCalculator.calculate(ENTRY, ENTRY.plusHours(2),
                    POLICY, List.of(discounts), false);
        }

        @Test
        @DisplayName("정률 할인은 총액에 비율로 적용된다")
        void 정률_할인() {
            assertThat(twoHoursWith(AppliedDiscount.rate("D10", "제휴", 10))
                    .finalAmount()).isEqualTo(4_500);
        }

        @Test
        @DisplayName("정액 할인은 총액에서 금액을 뺀다")
        void 정액_할인() {
            assertThat(twoHoursWith(AppliedDiscount.amount("D2K", "쿠폰", 2000))
                    .finalAmount()).isEqualTo(3_000);
        }

        @Test
        @DisplayName("정률과 정액을 함께 쓰면 정률을 먼저 적용한다")
        void 중복_할인() {
            // 5,000원 → 정률 10%(500원) + 정액 1,000원 = 1,500원 할인
            assertThat(twoHoursWith(
                    AppliedDiscount.rate("D10", "제휴", 10),
                    AppliedDiscount.amount("D1K", "쿠폰", 1000))
                    .finalAmount()).isEqualTo(3_500);
        }

        @Test
        @DisplayName("할인이 총액을 넘어도 음수가 되지 않는다")
        void 할인이_총액을_넘을_때() {
            assertThat(twoHoursWith(AppliedDiscount.amount("BIG", "과다", 99_000))
                    .finalAmount()).isZero();
        }

        @Test
        @DisplayName("무료 시간 할인은 금액 계산 전에 적용된다")
        void 무료시간_할인() {
            FeeBreakdown breakdown = ParkingFeeCalculator.calculate(
                    ENTRY, ENTRY.plusMinutes(40), POLICY,
                    List.of(AppliedDiscount.freeMinutes("V60", "방문", 60)), false);
            assertThat(breakdown.finalAmount()).isZero();
            assertThat(breakdown.chargeableMinutes()).isZero();
        }

        @Test
        @DisplayName("정기권은 할인보다 먼저 적용되어 전액 면제된다")
        void 정기권_면제() {
            FeeBreakdown breakdown = ParkingFeeCalculator.calculate(
                    ENTRY, ENTRY.plusHours(49), POLICY,
                    List.of(AppliedDiscount.rate("D10", "제휴", 10)), true);
            assertThat(breakdown.finalAmount()).isZero();
            assertThat(breakdown.exempt()).isTrue();
        }
    }

    @Nested
    @DisplayName("10원 절사")
    class RoundDown {

        @Test
        @DisplayName("1원 단위가 생기면 버린다")
        void 절사된다() {
            // 50분 → 1,500원, 7% 할인 105원 → 1,395원 → 1,390원
            FeeBreakdown breakdown = ParkingFeeCalculator.calculate(
                    ENTRY, ENTRY.plusMinutes(50), POLICY,
                    List.of(AppliedDiscount.rate("D7", "제휴", 7)), false);
            assertThat(breakdown.finalAmount()).isEqualTo(1_390);
        }

        @Test
        @DisplayName("절사한 금액은 할인액에 포함되어 합이 맞는다")
        void 합이_맞는다() {
            FeeBreakdown breakdown = ParkingFeeCalculator.calculate(
                    ENTRY, ENTRY.plusMinutes(50), POLICY,
                    List.of(AppliedDiscount.rate("D7", "제휴", 7)), false);
            assertThat(breakdown.grossAmount() - breakdown.discountAmount())
                    .isEqualTo(breakdown.finalAmount());
        }
    }
}
