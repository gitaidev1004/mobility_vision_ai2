package com.visionai.parking.domain.rental.contract;

import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * 계약의 네 가지 시각을 한 묶음으로 검증하는 순수 값 객체.
 *
 * <p>시각 검증을 엔티티의 setter 마다 흩어 두면, 예약 기간만 고치는 수정 API 를
 * 만들 때 인수 시각과의 관계를 빠뜨린다. 네 시각을 한 번에 들고 검증하면
 * 어떤 조합이 들어와도 같은 규칙이 적용된다.</p>
 *
 * @param rentFrom   예약 시작 시각
 * @param rentTo     예약 종료 시각
 * @param pickedUpAt 실제 인수 시각(아직이면 null)
 * @param returnedAt 실제 반납 시각(아직이면 null)
 */
public record ContractTimeline(OffsetDateTime rentFrom, OffsetDateTime rentTo,
                               OffsetDateTime pickedUpAt, OffsetDateTime returnedAt) {

    /** 예약 시각보다 이만큼 일찍 인수하는 것은 허용한다. */
    public static final Duration EARLY_PICKUP_LIMIT = Duration.ofHours(1);

    public ContractTimeline {
        if (rentFrom == null || rentTo == null) {
            throw new ContractStateException("RESERVATION_PERIOD_INVALID",
                    "대여 시작·종료 시각은 반드시 있어야 한다");
        }
        if (!rentTo.isAfter(rentFrom)) {
            throw new ContractStateException("RESERVATION_PERIOD_INVALID",
                    "대여 종료 시각이 시작 시각보다 빠르거나 같다");
        }
        if (returnedAt != null && pickedUpAt == null) {
            throw new ContractStateException("NOT_PICKED_UP_YET",
                    "인수 시각이 없는데 반납 시각이 있다");
        }
        if (returnedAt != null && returnedAt.isBefore(pickedUpAt)) {
            throw new ContractStateException("RETURN_BEFORE_PICKUP",
                    "반납 시각이 인수 시각보다 빠르다");
        }
    }

    /** 인수 시각을 채운 새 타임라인을 돌려준다. 값 객체이므로 자신은 바뀌지 않는다. */
    public ContractTimeline withPickedUpAt(OffsetDateTime at) {
        if (at == null) {
            throw new ContractStateException("INVALID_REQUEST", "인수 시각이 없다");
        }
        if (at.isBefore(rentFrom.minus(EARLY_PICKUP_LIMIT))) {
            throw new ContractStateException("CONTRACT_STATE_INVALID",
                    "예약 시작보다 1시간 넘게 이른 인수는 담당자 승인이 필요하다");
        }
        return new ContractTimeline(rentFrom, rentTo, at, returnedAt);
    }

    /** 반납 시각을 채운 새 타임라인을 돌려준다. */
    public ContractTimeline withReturnedAt(OffsetDateTime at) {
        if (at == null) {
            throw new ContractStateException("INVALID_REQUEST", "반납 시각이 없다");
        }
        return new ContractTimeline(rentFrom, rentTo, pickedUpAt, at);
    }

    /** 약정보다 늦게 반납했는가. */
    public boolean overdue() {
        return returnedAt != null && returnedAt.isAfter(rentTo);
    }

    /** 연체 시간(분). 연체가 아니면 0. */
    public long overdueMinutes() {
        return overdue() ? Duration.between(rentTo, returnedAt).toMinutes() : 0L;
    }

    /** 실제 대여 시간(분). 반납 전이면 -1. */
    public long usedMinutes() {
        if (pickedUpAt == null || returnedAt == null) {
            return -1L;
        }
        return Duration.between(pickedUpAt, returnedAt).toMinutes();
    }

    /** 약정 대여 시간(분) */
    public long plannedMinutes() {
        return Duration.between(rentFrom, rentTo).toMinutes();
    }
}
