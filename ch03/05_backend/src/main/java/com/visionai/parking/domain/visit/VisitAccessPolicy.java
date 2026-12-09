package com.visionai.parking.domain.visit;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.user.UserRole;
import com.visionai.parking.security.AppUserDetails;

import org.springframework.stereotype.Component;

/**
 * 방문 예약에 대한 '내 것인가'를 판정하는 접근 정책.
 *
 * <p>이 클래스가 3장에서 가장 중요한 파일이다. 역할 검사만으로는 막을 수
 * 없는 구멍을 여기서 막는다.</p>
 *
 * <p>{@code @PreAuthorize("hasRole('RESIDENT')")} 는 '입주민인가'만 묻는다.
 * 101동 701호 입주민이 {@code GET /api/v1/visits/88} 을 호출하면 그는
 * 분명히 입주민이므로 검사를 통과한다. 88번 예약이 902호의 것이라도
 * 그렇다. 역할은 '문을 열 자격'이고 소유권은 '이 방에 들어갈 자격'인데,
 * 스프링 시큐리티의 역할 검사는 앞의 것만 본다.</p>
 *
 * <p>그래서 서비스 계층에서 한 번 더 묻는다. 묻는 자리를 컨트롤러가 아니라
 * 서비스로 잡은 이유는, 예약을 건드리는 경로가 조회·취소·수정·입차 확인으로
 * 여럿이고 그중 하나만 빠뜨려도 구멍이 나기 때문이다. 엔티티를 꺼내 온
 * 직후에 이 정책을 통과시키는 것을 규칙으로 삼으면 빠뜨릴 자리가 줄어든다.</p>
 */
@Component
public class VisitAccessPolicy {

    /**
     * 이 예약을 읽어도 되는지 확인한다. 통과하지 못하면 예외를 던진다.
     *
     * <p>권한이 없을 때 404 가 아니라 403 을 돌려주는 선택에는 다툼이 있다.
     * 403 은 '그 번호의 예약이 존재한다'는 사실을 알려 주므로, 번호를 1부터
     * 올려 가며 예약 건수를 셀 수 있다. 이 교재는 403 을 쓰되 응답에
     * 세대나 차량번호를 담지 않는 쪽을 택했다. 관리사무소 직원이 민원
     * 전화를 받았을 때 '권한이 없다'와 '없는 예약이다'를 구분하지 못하면
     * 응대가 불가능하기 때문이다.</p>
     */
    public void checkRead(AppUserDetails user, VisitReservation reservation) {
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        if (isStaff(user)) {
            return;                       // 관리자와 경비는 단지 전체를 본다
        }
        if (!reservation.belongsTo(user.householdId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN_HOUSEHOLD,
                    "다른 세대의 방문 예약은 조회할 수 없습니다.");
        }
    }

    /**
     * 이 예약을 고치거나 취소해도 되는지 확인한다.
     *
     * <p>읽기보다 한 겹 더 좁다. 같은 세대여도 신청자 본인이 아니면 고칠 수
     * 없다. 한 세대에 여러 입주민 계정이 있는 단지에서, 배우자가 건 예약을
     * 다른 가족이 말없이 취소해 손님이 문 앞에서 막히는 일이 실제로 생긴다.</p>
     */
    public void checkModify(AppUserDetails user, VisitReservation reservation) {
        checkRead(user, reservation);
        if (isStaff(user)) {
            return;
        }
        if (!reservation.isRequestedBy(user.userId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN_OWNER,
                    "본인이 신청한 예약만 변경할 수 있습니다.");
        }
    }

    /** 승인·반려는 관리사무소만 할 수 있다. */
    public void checkApprove(AppUserDetails user) {
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        if (user.role() != UserRole.ADMIN && user.role() != UserRole.STAFF) {
            throw new BusinessException(ErrorCode.FORBIDDEN_ROLE,
                    "방문 예약 승인은 관리사무소만 할 수 있습니다.");
        }
    }

    /**
     * 조회 조건에 세대 제한을 강제로 끼워 넣는다.
     *
     * <p>목록 조회는 단건 조회보다 위험하다. 단건은 꺼낸 뒤 확인할 수 있지만
     * 목록은 질의에 조건이 빠지면 남의 세대 예약이 통째로 실려 나온다.
     * 그래서 조건 객체를 서비스로 넘기기 전에 이 함수를 반드시 거치게 하고,
     * 입주민이면 세대 번호를 덮어쓴다. 사용자가 보낸 householdId 는 믿지
     * 않는다.</p>
     */
    public VisitSearchCondition narrow(AppUserDetails user,
                                       VisitSearchCondition condition) {
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        if (isStaff(user)) {
            return condition;
        }
        return condition.forHousehold(user.householdId());
    }

    private boolean isStaff(AppUserDetails user) {
        return user.role() == UserRole.ADMIN || user.role() == UserRole.STAFF;
    }
}
