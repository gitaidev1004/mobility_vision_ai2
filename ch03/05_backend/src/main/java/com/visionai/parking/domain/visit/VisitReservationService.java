package com.visionai.parking.domain.visit;

import java.time.OffsetDateTime;
import java.util.List;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.vehicle.PlateNumbers;
import com.visionai.parking.domain.visit.dto.VisitRequestCommand;
import com.visionai.parking.domain.visit.dto.VisitResponse;
import com.visionai.parking.domain.visit.policy.VisitWindowPolicy;
import com.visionai.parking.security.AppUserDetails;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 방문 예약의 생성·변경·취소·조회를 담당한다.
 *
 * <p>이 클래스가 지키는 규칙은 네 가지다.</p>
 * <ol>
 *   <li>차량번호는 반드시 정규화해 저장한다. 화면에서 '12 가 3456'으로
 *       입력하든 '12-가-3456'으로 입력하든 DB 에는 한 가지 모양만 들어간다.
 *       그래야 입차 대조가 문자열 비교로 끝난다.</li>
 *   <li>시간 검증은 {@link VisitWindowPolicy} 에 맡긴다. 여기서 직접
 *       {@code isAfter} 를 쓰기 시작하면 규칙이 두 군데로 갈라진다.</li>
 *   <li>세대 제한은 {@link VisitAccessPolicy} 를 통과한 뒤에만 건드린다.</li>
 *   <li>기간 겹침은 애플리케이션에서 한 번, DB 에서 한 번 막는다.</li>
 * </ol>
 *
 * <p>4번이 번거로워 보이지만 둘 다 필요하다. 애플리케이션 검사만 두면
 * 두 요청이 동시에 들어왔을 때 둘 다 '겹치는 예약 없음'을 보고 통과한다.
 * DB 제약만 두면 사용자에게 보여 줄 메시지가 드라이버 예외 문자열뿐이다.</p>
 */
@Service
public class VisitReservationService {

    private final VisitReservationRepository repository;
    private final VisitAccessPolicy accessPolicy;
    private final VisitWindowPolicy windowPolicy;
    private final VisitAuditService auditService;

    public VisitReservationService(VisitReservationRepository repository,
                                   VisitAccessPolicy accessPolicy,
                                   VisitWindowPolicy windowPolicy,
                                   VisitAuditService auditService) {
        this.repository = repository;
        this.accessPolicy = accessPolicy;
        this.windowPolicy = windowPolicy;
        this.auditService = auditService;
    }

    /** 방문 예약을 만든다. */
    @Transactional
    public VisitResponse create(AppUserDetails user, VisitRequestCommand command) {
        Long householdId = resolveHousehold(user, command.householdId());
        String plateNumber = normalizePlate(command.plateNumber());
        OffsetDateTime now = OffsetDateTime.now();

        String invalid = windowPolicy.validateWindow(
                command.visitFrom(), command.visitTo(), now);
        if (invalid != null) {
            throw new BusinessException(ErrorCode.INVALID_VISIT_WINDOW, invalid);
        }
        ensureNoOverlap(householdId, plateNumber, command.visitFrom(),
                command.visitTo(), null);

        VisitReservation reservation = VisitReservation.request(
                householdId, user.userId(), plateNumber, command.visitorName(),
                command.purpose(), command.visitFrom(), command.visitTo());

        VisitReservation saved = save(reservation);
        auditService.record(AuditAction.CREATE, "VISIT", saved.getId(), user,
                null, describe(saved), command.purpose());
        return VisitResponse.from(saved);
    }

    /** 예약 한 건을 본다. 접근 정책을 반드시 거친다. */
    @Transactional(readOnly = true)
    public VisitResponse get(AppUserDetails user, Long visitId) {
        VisitReservation reservation = find(visitId);
        accessPolicy.checkRead(user, reservation);
        return VisitResponse.from(reservation);
    }

    /** 조건으로 예약 목록을 찾는다. 조건은 접근 정책이 먼저 좁힌다. */
    @Transactional(readOnly = true)
    public List<VisitResponse> search(AppUserDetails user,
                                      VisitSearchCondition condition) {
        VisitSearchCondition narrowed = accessPolicy.narrow(user, condition);
        return repository.search(narrowed).stream().map(VisitResponse::from).toList();
    }

    /** 방문 시간을 바꾼다. 바뀌면 승인은 무효가 된다. */
    @Transactional
    public VisitResponse reschedule(AppUserDetails user, Long visitId,
                                    OffsetDateTime from, OffsetDateTime to) {
        VisitReservation reservation = find(visitId);
        accessPolicy.checkModify(user, reservation);

        String invalid = windowPolicy.validateWindow(from, to, OffsetDateTime.now());
        if (invalid != null) {
            throw new BusinessException(ErrorCode.INVALID_VISIT_WINDOW, invalid);
        }
        ensureNoOverlap(reservation.getHouseholdId(), reservation.getPlateNumber(),
                from, to, visitId);

        String before = describe(reservation);
        reservation.reschedule(from, to);
        VisitReservation saved = save(reservation);
        auditService.record(AuditAction.RESCHEDULE, "VISIT", visitId, user,
                before, describe(saved), null);
        return VisitResponse.from(saved);
    }

    /** 예약을 취소한다. */
    @Transactional
    public VisitResponse cancel(AppUserDetails user, Long visitId) {
        VisitReservation reservation = find(visitId);
        accessPolicy.checkModify(user, reservation);

        String before = describe(reservation);
        reservation.cancel();
        VisitReservation saved = repository.save(reservation);
        auditService.record(AuditAction.CANCEL, "VISIT", visitId, user,
                before, describe(saved), null);
        return VisitResponse.from(saved);
    }

    /** 입차 대조에 쓸 '지금 살아 있는 예약'을 모아 준다. */
    @Transactional(readOnly = true)
    public List<VisitReservation> activeAt(OffsetDateTime moment, int graceMinutes) {
        return repository.findActiveAround(
                moment.minusMinutes(graceMinutes), moment.plusMinutes(graceMinutes));
    }

    // ------------------------------------------------------------ 내부

    private VisitReservation find(Long visitId) {
        return repository.findById(visitId)
                .orElseThrow(() -> new BusinessException(ErrorCode.VISIT_NOT_FOUND));
    }

    /**
     * 세대 번호를 정한다.
     *
     * <p>입주민이 보낸 householdId 는 쓰지 않는다. 요청 본문의 값을 믿으면
     * 남의 세대 이름으로 예약을 거는 길이 열린다. 관리사무소 계정만 값을
     * 지정할 수 있다.</p>
     */
    private Long resolveHousehold(AppUserDetails user, Long requested) {
        if (user.isStaff()) {
            if (requested == null) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST,
                        "관리사무소가 대신 예약할 때는 세대를 지정해야 합니다.");
            }
            return requested;
        }
        if (user.householdId() == null) {
            throw new BusinessException(ErrorCode.HOUSEHOLD_NOT_FOUND,
                    "세대가 지정되지 않은 계정입니다. 관리사무소에 문의해 주세요.");
        }
        return user.householdId();
    }

    private String normalizePlate(String raw) {
        String plateNumber = PlateNumbers.normalize(raw);
        if (!PlateNumbers.isValid(plateNumber)) {
            throw new BusinessException(ErrorCode.INVALID_PLATE_NUMBER,
                    "차량번호를 다시 확인해 주세요: " + raw);
        }
        return plateNumber;
    }

    private void ensureNoOverlap(Long householdId, String plateNumber,
                                 OffsetDateTime from, OffsetDateTime to,
                                 Long exceptId) {
        List<VisitReservation> overlapped = repository.findOverlapping(
                householdId, plateNumber, from, to);
        boolean conflict = overlapped.stream()
                .anyMatch(item -> !item.getId().equals(exceptId));
        if (conflict) {
            throw new BusinessException(ErrorCode.DUPLICATE_VISIT,
                    "같은 차량으로 겹치는 시간에 이미 예약이 있습니다.");
        }
    }

    /**
     * 저장하면서 DB 제약 위반을 업무 예외로 바꾼다.
     *
     * <p>동시 요청으로 애플리케이션 검사를 빠져나간 건은 여기서 걸린다.
     * 배타 제약에 걸리면 PostgreSQL 이 23P01 을 돌려주고, 스프링은
     * DataIntegrityViolationException 으로 감싼다. 그대로 두면 사용자는
     * 500 과 알 수 없는 영문 메시지를 본다.</p>
     */
    private VisitReservation save(VisitReservation reservation) {
        try {
            return repository.saveAndFlush(reservation);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(ErrorCode.DUPLICATE_VISIT,
                    "같은 차량으로 겹치는 시간에 이미 예약이 있습니다.", ex);
        }
    }

    private String describe(VisitReservation reservation) {
        return String.format("%s %s~%s %s", reservation.getPlateNumber(),
                reservation.getVisitFrom(), reservation.getVisitTo(),
                reservation.getStatus());
    }
}
