package com.visionai.parking.domain.visit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.OffsetDateTime;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.domain.visit.policy.WindowVerdict;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 예약 상태 전이 시험. */
class VisitReservationTest {

    private VisitReservation newReservation() {
        return VisitReservation.request(101L, 1L, "12가3456", "김방문", "방문",
                OffsetDateTime.now().plusHours(1), OffsetDateTime.now().plusHours(3));
    }

    @Test
    @DisplayName("승인하면 승인자와 시각이 남는다")
    void approve() {
        VisitReservation reservation = newReservation();
        OffsetDateTime now = OffsetDateTime.now();
        reservation.approve(9L, now);
        assertThat(reservation.getStatus()).isEqualTo(VisitStatus.APPROVED);
        assertThat(reservation.getApprovedBy()).isEqualTo(9L);
        assertThat(reservation.getApprovedAt()).isEqualTo(now);
    }

    @Test
    @DisplayName("이미 승인한 건을 다시 승인할 수 없다")
    void approveTwice() {
        VisitReservation reservation = newReservation();
        reservation.approve(9L, OffsetDateTime.now());
        assertThatThrownBy(() -> reservation.approve(9L, OffsetDateTime.now()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("반려 사유가 없으면 반려할 수 없다")
    void rejectNeedsReason() {
        assertThatThrownBy(() -> newReservation().reject(9L, OffsetDateTime.now(), " "))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("반려 사유");
    }

    @Test
    @DisplayName("입차한 예약은 취소할 수 없다")
    void cannotCancelAfterEntry() {
        VisitReservation reservation = newReservation();
        reservation.approve(9L, OffsetDateTime.now());
        reservation.markEntered(OffsetDateTime.now(), WindowVerdict.ON_TIME);
        assertThatThrownBy(reservation::cancel)
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("시간을 바꾸면 승인이 풀린다")
    void rescheduleResetsApproval() {
        VisitReservation reservation = newReservation();
        reservation.approve(9L, OffsetDateTime.now());
        reservation.reschedule(OffsetDateTime.now().plusDays(1),
                OffsetDateTime.now().plusDays(1).plusHours(2));
        assertThat(reservation.getStatus()).isEqualTo(VisitStatus.REQUESTED);
        assertThat(reservation.getApprovedAt()).isNull();
    }

    @Test
    @DisplayName("반려된 예약은 입차 처리할 수 없다")
    void rejectedCannotEnter() {
        VisitReservation reservation = newReservation();
        reservation.reject(9L, OffsetDateTime.now(), "세대 확인 불가");
        assertThatThrownBy(() -> reservation.markEntered(
                OffsetDateTime.now(), WindowVerdict.ON_TIME))
                .isInstanceOf(BusinessException.class);
    }
}
