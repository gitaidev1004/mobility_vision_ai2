package com.visionai.parking.domain.parking.fee;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 주차 요금 계산기. 스프링도 JPA도 쓰지 않는 순수 자바 클래스다.
 *
 * <p>요금 계산은 이 시스템에서 가장 많이 다투게 되는 자리다. 1분 차이로
 * 금액이 달라지고, 할인과 정기권이 겹치면 순서에 따라 결과가 바뀐다. 그래서
 * 계산 규칙만 따로 떼어 내 프레임워크 없이 시험할 수 있게 만들었다.
 * {@code tools/FeeSelfCheck.java} 가 이 클래스를 JDK 만으로 수십 가지
 * 경계값에 대해 돌린다.</p>
 *
 * <p>적용 순서는 아래와 같이 고정한다. 순서를 바꾸면 같은 입력에서 다른
 * 금액이 나오므로, 이 순서 자체가 업무 규칙이다.</p>
 *
 * <ol>
 *   <li>정기권 차량이면 전액 면제하고 끝낸다</li>
 *   <li>무료 시간(정책 + 시간 할인)을 주차 시간에서 뺀다</li>
 *   <li>남은 시간을 24시간 단위로 잘라 하루치씩 더한다</li>
 *   <li>정률 할인을 총액에 적용한다</li>
 *   <li>정액 할인을 더한다</li>
 *   <li>할인 합계가 총액을 넘지 않게 자른다</li>
 *   <li>10원 단위로 절사한다</li>
 * </ol>
 */
public final class ParkingFeeCalculator {

    /** 하루를 분으로 나타낸 값. 일 상한을 적용하는 단위다. */
    private static final long MINUTES_PER_DAY = 24L * 60L;

    private ParkingFeeCalculator() {
    }

    /**
     * 두 시각의 차이를 분으로 환산한다. 초는 <b>올림</b>한다.
     *
     * <p>30분 0초에 나가면 기본요금, 30분 1초에 나가면 추가요금이다. 초를
     * 버리면 30분 59초까지 기본요금이 되어 주차장이 손해를 보고, 올리면
     * 이용자가 항의한다. 이 교재는 올리는 쪽을 택하고 대신 무료 시간을 둔다.
     * 자바의 정수 나눗셈은 버림이므로 59 를 더한 뒤 나누면 올림이 된다.</p>
     *
     * <p>{@link Duration#between} 은 두 {@link OffsetDateTime} 의 실제 시간
     * 간격을 주므로, 두 시각의 시간대가 서로 달라도 값이 흔들리지 않는다.</p>
     */
    public static long minutesBetween(OffsetDateTime entryAt, OffsetDateTime exitAt) {
        if (entryAt == null || exitAt == null) {
            throw new IllegalArgumentException("입차·출차 시각이 모두 필요하다.");
        }
        long seconds = Duration.between(entryAt, exitAt).getSeconds();
        if (seconds <= 0) {
            return 0L;
        }
        return (seconds + 59) / 60;
    }

    /**
     * 하루치 금액을 계산한다. 24시간을 넘는 주차는 바깥에서 하루씩 잘라
     * 이 메서드를 여러 번 부른다.
     *
     * <p>일 상한을 여기서 적용하는 것이 핵심이다. 전체 시간에 한 번만
     * 적용하면 이틀을 세워 둔 차량도 하루치 상한만 내게 된다.</p>
     */
    public static long dayAmount(long minutes, FeePolicy policy) {
        if (minutes <= 0) {
            return 0L;
        }
        if (minutes <= policy.baseMinutes()) {
            return policy.baseFee();
        }
        long excess = minutes - policy.baseMinutes();
        long units = ceilDiv(excess, policy.unitMinutes());
        long amount = policy.baseFee() + units * policy.unitFee();
        if (policy.hasDailyCap()) {
            amount = Math.min(amount, policy.dailyCap());
        }
        return amount;
    }

    /**
     * 과금 대상 시간 전체에 대한 할인 전 금액을 구한다.
     *
     * <p>24시간씩 잘라 {@link #dayAmount} 를 되풀이한다. 마지막 조각은 24시간
     * 미만이므로 상한에 걸리지 않고 실제 사용분만 계산된다.</p>
     */
    public static long grossAmount(long chargeableMinutes, FeePolicy policy) {
        long total = 0L;
        long remaining = chargeableMinutes;
        while (remaining > 0) {
            long chunk = Math.min(remaining, MINUTES_PER_DAY);
            total += dayAmount(chunk, policy);
            remaining -= chunk;
        }
        return total;
    }

    /** 10원 단위로 절사한다. 1원·5원 거스름돈을 만들지 않기 위해서다. */
    public static long floorToTen(long amount) {
        return amount - (amount % 10);
    }

    /**
     * 정기권 없이, 할인 없이 계산한다.
     */
    public static FeeBreakdown calculate(OffsetDateTime entryAt,
                                         OffsetDateTime exitAt,
                                         FeePolicy policy) {
        return calculate(entryAt, exitAt, policy, List.of(), false);
    }

    /**
     * 주차 요금을 계산해 내역을 돌려준다.
     *
     * @param entryAt       입차 시각
     * @param exitAt        출차 시각
     * @param policy        적용할 요금 정책
     * @param discounts     적용할 할인 목록(없으면 빈 목록)
     * @param hasSeasonPass 유효한 정기권 보유 여부
     */
    public static FeeBreakdown calculate(OffsetDateTime entryAt,
                                         OffsetDateTime exitAt,
                                         FeePolicy policy,
                                         List<AppliedDiscount> discounts,
                                         boolean hasSeasonPass) {
        long parkedMinutes = minutesBetween(entryAt, exitAt);
        List<AppliedDiscount> applied =
                discounts == null ? List.of() : List.copyOf(discounts);

        // 1) 정기권은 다른 규칙을 모두 건너뛴다. 할인을 함께 적용하려 들면
        //    0원에서 또 깎는 꼴이 되어 음수 금액이 나올 수 있다.
        if (hasSeasonPass) {
            return FeeBreakdown.exempt(parkedMinutes);
        }

        // 2) 무료 시간을 먼저 뺀다. 정책의 기본 무료 시간에 시간 할인을 더한다.
        long freeMinutes = policy.freeMinutes();
        for (AppliedDiscount discount : applied) {
            if (discount.kind() == DiscountKind.FREE_MINUTES) {
                freeMinutes += discount.value();
            }
        }
        long chargeableMinutes = Math.max(0L, parkedMinutes - freeMinutes);
        if (chargeableMinutes == 0L) {
            return new FeeBreakdown(parkedMinutes, Math.min(freeMinutes, parkedMinutes),
                    0, 0, 0, 0, 0, false, applied);
        }

        // 3) 24시간 단위로 잘라 총액을 구한다.
        long gross = grossAmount(chargeableMinutes, policy);
        int dayCount = (int) ceilDiv(chargeableMinutes, MINUTES_PER_DAY);

        // 4) 정률 할인을 먼저 적용한다. 정액을 먼저 빼면 남은 금액에 비율이
        //    걸려 할인폭이 줄고, 같은 쿠폰인데 순서에 따라 금액이 달라진다.
        long discountTotal = 0L;
        for (AppliedDiscount discount : applied) {
            if (discount.kind() == DiscountKind.RATE) {
                discountTotal += gross * discount.value() / 100L;
            }
        }
        // 5) 정액 할인을 더한다.
        for (AppliedDiscount discount : applied) {
            if (discount.kind() == DiscountKind.AMOUNT) {
                discountTotal += discount.value();
            }
        }

        // 6) 할인이 총액을 넘으면 총액까지만 깎는다. 거스름돈을 내주지 않는다.
        discountTotal = Math.min(discountTotal, gross);

        // 7) 10원 단위 절사.
        long finalAmount = floorToTen(gross - discountTotal);

        return new FeeBreakdown(parkedMinutes, freeMinutes, chargeableMinutes,
                dayCount, gross, gross - finalAmount, finalAmount, false, applied);
    }

    /**
     * 출차 전에 보여 주는 예상 금액. 지금 나간다고 가정하고 계산한다.
     */
    public static FeeBreakdown estimate(OffsetDateTime entryAt, OffsetDateTime now,
                                        FeePolicy policy,
                                        List<AppliedDiscount> discounts,
                                        boolean hasSeasonPass) {
        return calculate(entryAt, now, policy, discounts, hasSeasonPass);
    }

    /**
     * 하루 단위 금액을 순서대로 돌려준다. 장기 주차 영수증의 상세 내역에 쓴다.
     */
    public static List<Long> dailyAmounts(long chargeableMinutes, FeePolicy policy) {
        List<Long> amounts = new ArrayList<>();
        long remaining = chargeableMinutes;
        while (remaining > 0) {
            long chunk = Math.min(remaining, MINUTES_PER_DAY);
            amounts.add(dayAmount(chunk, policy));
            remaining -= chunk;
        }
        return amounts;
    }

    /** 올림 나눗셈. 음수를 다루지 않으므로 단순한 형태로 충분하다. */
    private static long ceilDiv(long value, long divisor) {
        return (value + divisor - 1) / divisor;
    }
}
