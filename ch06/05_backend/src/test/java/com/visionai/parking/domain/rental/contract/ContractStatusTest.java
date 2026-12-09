package com.visionai.parking.domain.rental.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 계약 상태 전이 테스트. */
class ContractStatusTest {

    @Test
    @DisplayName("예약 → 인수 → 반납 → 종료로만 흐른다")
    void happyPath() {
        ContractStatus status = ContractStatus.RESERVED;
        status = status.pickUp();
        assertThat(status).isEqualTo(ContractStatus.PICKED_UP);
        status = status.giveBack();
        assertThat(status).isEqualTo(ContractStatus.RETURNED);
        status = status.close();
        assertThat(status).isEqualTo(ContractStatus.CLOSED);
        assertThat(status.terminal()).isTrue();
    }

    @Test
    @DisplayName("중복 인수는 거부된다")
    void duplicatedPickUpIsRejected() {
        assertThatThrownBy(() -> ContractStatus.PICKED_UP.pickUp())
                .isInstanceOf(ContractStateException.class)
                .satisfies(error -> assertThat(((ContractStateException) error).code())
                        .isEqualTo("ALREADY_PICKED_UP"));
    }

    @Test
    @DisplayName("중복 반납은 거부된다")
    void duplicatedReturnIsRejected() {
        assertThatThrownBy(() -> ContractStatus.RETURNED.giveBack())
                .isInstanceOf(ContractStateException.class);
    }

    @Test
    @DisplayName("예약과 인수 상태만 차량을 점유한다")
    void occupyingStates() {
        assertThat(ContractStatus.RESERVED.occupying()).isTrue();
        assertThat(ContractStatus.PICKED_UP.occupying()).isTrue();
        assertThat(ContractStatus.RETURNED.occupying()).isFalse();
        assertThat(ContractStatus.CANCELLED.occupying()).isFalse();
    }
}
