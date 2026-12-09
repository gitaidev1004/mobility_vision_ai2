package com.visionai.parking.domain.parking.fee;

/**
 * 주차 요금 정책 값. 프레임워크에 의존하지 않는 순수 값 객체다.
 *
 * <p>JPA 엔티티와 분리한 이유가 있다. 엔티티는 영속성 컨텍스트에 묶여 있어
 * 값 하나를 바꿔 시험하려면 스프링을 띄워야 한다. 계산에 필요한 값만 담은
 * record 를 따로 두면 JDK 만으로 수백 가지 경계값을 몇 초 만에 돌릴 수 있다.</p>
 *
 * <p>금액은 모두 정수(원)다. 부동소수를 쓰면 0.1 을 열 번 더해도 1 이 되지
 * 않는 문제가 요금 합계에서 그대로 드러난다.</p>
 *
 * @param baseMinutes 기본요금이 적용되는 구간(분)
 * @param baseFee     기본 시간까지의 금액(원)
 * @param unitMinutes 기본 시간을 넘긴 뒤의 과금 단위(분)
 * @param unitFee     추가 단위마다 붙는 금액(원)
 * @param dailyCap    24시간당 최대 금액(원). 0 이면 상한 없음
 * @param freeMinutes 과금하지 않는 처음 구간(분)
 */
public record FeePolicy(
        int baseMinutes,
        int baseFee,
        int unitMinutes,
        int unitFee,
        int dailyCap,
        int freeMinutes
) {

    public FeePolicy {
        if (baseMinutes < 0 || unitMinutes <= 0) {
            throw new IllegalArgumentException(
                    "기본 시간은 0 이상, 추가 단위는 1 이상이어야 한다.");
        }
        if (baseFee < 0 || unitFee < 0 || dailyCap < 0 || freeMinutes < 0) {
            throw new IllegalArgumentException("금액과 시간은 음수일 수 없다.");
        }
    }

    /** 교재 실습에서 기준으로 삼는 정책: 30분 1,000원 / 10분 500원 / 일 20,000원. */
    public static FeePolicy standard() {
        return new FeePolicy(30, 1000, 10, 500, 20000, 10);
    }

    /** 일 상한이 설정되어 있는지 확인한다. */
    public boolean hasDailyCap() {
        return dailyCap > 0;
    }
}
