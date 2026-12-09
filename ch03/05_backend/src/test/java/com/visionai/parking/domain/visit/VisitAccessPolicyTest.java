package com.visionai.parking.domain.visit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.OffsetDateTime;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.domain.user.UserRole;
import com.visionai.parking.security.AppUserDetails;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 세대 범위 제한 시험.
 *
 * <p>이 시험이 깨지면 남의 세대 예약이 보인다는 뜻이다. 다른 시험은
 * 실패해도 기능이 안 될 뿐이지만, 이 시험의 실패는 사고다.</p>
 */
class VisitAccessPolicyTest {

    private final VisitAccessPolicy policy = new VisitAccessPolicy();

    private final AppUserDetails resident101 =
            AppUserDetails.ofToken(1L, "resident101", UserRole.RESIDENT, 101L);
    private final AppUserDetails resident902 =
            AppUserDetails.ofToken(2L, "resident902", UserRole.RESIDENT, 902L);
    private final AppUserDetails spouse101 =
            AppUserDetails.ofToken(3L, "spouse101", UserRole.RESIDENT, 101L);
    private final AppUserDetails staff =
            AppUserDetails.ofToken(9L, "staff01", UserRole.STAFF, null);

    private VisitReservation reservationOf101() {
        return VisitReservation.request(101L, 1L, "12가3456", "김방문", "택배",
                OffsetDateTime.now().plusHours(1), OffsetDateTime.now().plusHours(3));
    }

    @Test
    @DisplayName("자기 세대 예약은 읽을 수 있다")
    void ownHouseholdCanRead() {
        assertThatCode(() -> policy.checkRead(resident101, reservationOf101()))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("다른 세대 예약은 읽을 수 없다")
    void otherHouseholdCannotRead() {
        assertThatThrownBy(() -> policy.checkRead(resident902, reservationOf101()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("다른 세대");
    }

    @Test
    @DisplayName("같은 세대여도 신청자가 아니면 바꿀 수 없다")
    void sameHouseholdDifferentOwnerCannotModify() {
        assertThatThrownBy(() -> policy.checkModify(spouse101, reservationOf101()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("본인이 신청한");
    }

    @Test
    @DisplayName("관리직원은 모든 세대를 본다")
    void staffSeesEverything() {
        assertThatCode(() -> policy.checkRead(staff, reservationOf101()))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("입주민이 보낸 세대 조건은 자기 세대로 덮어써진다")
    void narrowOverwritesHousehold() {
        VisitSearchCondition forged =
                new VisitSearchCondition(902L, null, null, null, null);
        assertThat(policy.narrow(resident101, forged).householdId()).isEqualTo(101L);
    }

    @Test
    @DisplayName("관리직원의 조회 조건은 좁히지 않는다")
    void staffConditionUntouched() {
        VisitSearchCondition all = new VisitSearchCondition(null, null, null, null, null);
        assertThat(policy.narrow(staff, all).householdId()).isNull();
    }

    @Test
    @DisplayName("입주민은 승인할 수 없다")
    void residentCannotApprove() {
        assertThatThrownBy(() -> policy.checkApprove(resident101))
                .isInstanceOf(BusinessException.class);
    }
}
