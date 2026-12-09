package com.visionai.parking.domain.parking.session;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.parking.fee.FeeBreakdown;
import com.visionai.parking.domain.parking.fee.FeeService;
import com.visionai.parking.domain.parking.lot.ParkingLot;
import com.visionai.parking.domain.parking.lot.ParkingLotRepository;
import com.visionai.parking.domain.parking.pass.PassStatus;
import com.visionai.parking.domain.parking.pass.SeasonPass;
import com.visionai.parking.domain.parking.pass.SeasonPassRepository;
import com.visionai.parking.domain.parking.session.dto.EntryRequest;
import com.visionai.parking.domain.parking.session.dto.ExitRequest;
import com.visionai.parking.domain.parking.session.dto.FeePreview;
import com.visionai.parking.domain.parking.session.dto.SessionResponse;
import com.visionai.parking.domain.vehicle.PlateNumbers;
import com.visionai.parking.domain.vehicle.Vehicle;
import com.visionai.parking.domain.vehicle.VehicleRepository;

/**
 * 입차·출차 업무 서비스.
 *
 * <p>AI 서버는 "번호판이 무엇으로 읽혔는가"까지만 책임진다. 그 번호로 누가
 * 언제 들어왔고 얼마를 내야 하는지는 전적으로 이 클래스의 몫이다.</p>
 *
 * <p>이 서비스의 설계에서 가장 공들인 부분은 <b>중복 요청 처리</b>다. 차단기
 * 카메라는 차 한 대에 사진을 여러 장 찍는다. 네트워크가 끊겼다 붙으면 같은
 * 입차 요청이 두 번 들어온다. 애플리케이션에서 존재 여부를 먼저 확인하는
 * 것만으로는 부족하다. 두 요청이 동시에 확인을 통과한 뒤 나란히 저장하는
 * 창이 열려 있기 때문이다. 그래서 DB 의 부분 유일 인덱스를 2차 방어선으로
 * 두고, 그 위반을 업무 예외로 바꿔 준다.</p>
 */
@Service
@Transactional(readOnly = true)
public class ParkingSessionService {

    private static final Logger log =
            LoggerFactory.getLogger(ParkingSessionService.class);

    /** 화면 표시와 정기권 날짜 판정에 쓰는 시간대. */
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final ParkingSessionRepository sessionRepository;
    private final ParkingLotRepository lotRepository;
    private final VehicleRepository vehicleRepository;
    private final SeasonPassRepository passRepository;
    private final FeeService feeService;

    public ParkingSessionService(ParkingSessionRepository sessionRepository,
                                 ParkingLotRepository lotRepository,
                                 VehicleRepository vehicleRepository,
                                 SeasonPassRepository passRepository,
                                 FeeService feeService) {
        this.sessionRepository = sessionRepository;
        this.lotRepository = lotRepository;
        this.vehicleRepository = vehicleRepository;
        this.passRepository = passRepository;
        this.feeService = feeService;
    }

    // ------------------------------------------------------------- 입차
    /**
     * 입차 이벤트를 받아 주차 세션을 연다.
     *
     * <p>등록되지 않은 차량이어도 거절하지 않는다. 방문 차량이 전체의 절반이
     * 넘는 주차장에서 미등록 차량을 막으면 차단기가 열리지 않는다. 차량
     * 테이블과의 연결은 있으면 걸고, 없으면 번호만 들고 세션을 연다.</p>
     */
    @Transactional
    public SessionResponse enter(EntryRequest request) {
        ParkingLot lot = getLot(request.lotId());
        String plateNumber = normalizePlate(request.plateNumber());
        OffsetDateTime entryAt = request.entryAt() != null
                ? request.entryAt() : OffsetDateTime.now();

        // 1차 방어: 이미 들어와 있는지 확인한다. 대부분의 중복은 여기서 걸린다.
        if (sessionRepository.existsByLotIdAndPlateNumberAndStatus(
                lot.getId(), plateNumber, SessionStatus.OPEN)) {
            throw new BusinessException(ErrorCode.SESSION_ALREADY_OPEN,
                    "이미 입차 처리된 차량입니다: " + plateNumber);
        }

        Vehicle vehicle = vehicleRepository.findByPlateNumber(plateNumber)
                .orElse(null);
        ParkingSession session = ParkingSession.open(
                lot, plateNumber, vehicle, entryAt, request.recognitionLogId());

        // 2차 방어: 동시에 들어온 두 요청이 모두 1차를 통과했을 때를 막는다.
        //
        // flush() 를 명시적으로 부르는 것이 핵심이다. 부르지 않으면 INSERT 가
        // 트랜잭션 끝에 나가고, 그때 터진 제약 위반은 이 try 블록 밖이라
        // 잡을 수 없다. 그러면 사용자는 500 오류를 보게 된다.
        try {
            sessionRepository.save(session);
            sessionRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            log.warn("중복 입차가 DB 제약에서 걸렸다: lot={} plate={}",
                    lot.getId(), plateNumber);
            throw new BusinessException(ErrorCode.SESSION_ALREADY_OPEN,
                    "이미 입차 처리된 차량입니다: " + plateNumber, ex);
        }

        log.info("입차: lot={} plate={} at={}", lot.getId(), plateNumber, entryAt);
        return SessionResponse.from(session);
    }

    // ------------------------------------------------------------- 출차
    /**
     * 출차 이벤트를 받아 요금을 계산하고 세션을 닫는다.
     *
     * <p>입차 기록이 없는 차량이 출차 카메라에 먼저 잡히는 일은 실제로
     * 일어난다. 입차 때 인식에 실패했거나, 시스템 도입 전에 들어와 있던
     * 차량이다. 이때 예외를 던지고 차단기를 닫아 두면 현장에서 민원이 된다.
     * {@code allowMissingEntry} 가 켜져 있으면 미확인 세션을 만들어 두고,
     * 정산 담당자가 나중에 손으로 맞출 수 있게 한다.</p>
     */
    @Transactional
    public SessionResponse exit(ExitRequest request) {
        ParkingLot lot = getLot(request.lotId());
        String plateNumber = normalizePlate(request.plateNumber());
        OffsetDateTime exitAt = request.exitAt() != null
                ? request.exitAt() : OffsetDateTime.now();

        ParkingSession session = sessionRepository
                .findByLotIdAndPlateNumberAndStatus(
                        lot.getId(), plateNumber, SessionStatus.OPEN)
                .orElseGet(() -> openRecoverySession(lot, plateNumber, exitAt,
                        request.allowMissingEntry()));

        if (exitAt.isBefore(session.getEntryAt())) {
            throw new BusinessException(ErrorCode.INVALID_EXIT_TIME,
                    "출차 시각이 입차 시각보다 빠릅니다: " + exitAt);
        }

        SeasonPass pass = findValidPass(lot.getId(), plateNumber, exitAt);
        FeeBreakdown breakdown = feeService.calculate(
                lot.getId(), session.getEntryAt(), exitAt,
                request.discountCodes(), pass != null);

        session.close(exitAt, breakdown, request.recognitionLogId(),
                pass != null ? pass.getId() : null);
        sessionRepository.flush();

        log.info("출차: lot={} plate={} 분={} 청구={}", lot.getId(), plateNumber,
                breakdown.parkedMinutes(), breakdown.finalAmount());
        return SessionResponse.from(session, breakdown);
    }

    /**
     * 입차 기록이 없을 때 쓰는 복구용 세션.
     *
     * <p>입차 시각을 '지금'으로 두면 주차 시간이 0분이 되어 요금이 0원이 된다.
     * 그렇다고 임의로 길게 잡으면 이용자가 손해를 본다. 이 교재는 당일
     * 영업 시작 시각으로 두고 메모를 남긴다. 담당자가 입구 녹화를 확인해
     * 실제 입차 시각으로 고치는 것을 전제로 한 값이다.</p>
     */
    private ParkingSession openRecoverySession(ParkingLot lot, String plateNumber,
                                               OffsetDateTime exitAt,
                                               boolean allowMissingEntry) {
        if (!allowMissingEntry) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND,
                    "입차 기록을 찾을 수 없습니다: " + plateNumber);
        }
        OffsetDateTime assumedEntry = exitAt
                .atZoneSameInstant(SEOUL)
                .toLocalDate()
                .atTime(lot.getOpenTime())
                .atZone(SEOUL)
                .toOffsetDateTime();
        if (assumedEntry.isAfter(exitAt)) {
            assumedEntry = exitAt;
        }

        ParkingSession session = ParkingSession.open(
                lot, plateNumber, null, assumedEntry, null);
        session.correctPlateNumber(plateNumber,
                "입차 기록 없음 — 영업 시작 시각으로 가정, 확인 필요");
        sessionRepository.save(session);
        sessionRepository.flush();
        log.warn("입차 기록 없는 출차: lot={} plate={} 가정입차={}",
                lot.getId(), plateNumber, assumedEntry);
        return session;
    }

    // ------------------------------------------------------------- 조회
    /** 출차 전에 보여 주는 예상 금액. 결제 화면이 먼저 부른다. */
    public FeePreview preview(Long lotId, String plateNumber,
                              List<String> discountCodes) {
        String normalized = normalizePlate(plateNumber);
        ParkingSession session = sessionRepository
                .findByLotIdAndPlateNumberAndStatus(
                        lotId, normalized, SessionStatus.OPEN)
                .orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND,
                        "주차 중인 차량이 아닙니다: " + normalized));

        OffsetDateTime now = OffsetDateTime.now();
        SeasonPass pass = findValidPass(lotId, normalized, now);
        FeeBreakdown breakdown = feeService.calculate(
                lotId, session.getEntryAt(), now, discountCodes, pass != null);
        return FeePreview.of(session, breakdown, pass != null);
    }

    /** 차량번호로 주차 이력을 찾는다. */
    public List<SessionResponse> historyOf(String plateNumber, int limit) {
        return sessionRepository
                .findByPlateNumberOrderByEntryAtDesc(
                        normalizePlate(plateNumber), PageRequest.of(0, limit))
                .stream().map(SessionResponse::from).toList();
    }

    /** 현재 주차 중인 차량 목록. */
    public List<SessionResponse> parkedNow(Long lotId) {
        return sessionRepository
                .findByLotIdAndStatusOrderByEntryAtDesc(lotId, SessionStatus.OPEN)
                .stream().map(SessionResponse::from).toList();
    }

    /** 최근 입·출차 이벤트. */
    public List<SessionResponse> recentEvents(Long lotId, int limit) {
        return sessionRepository.findRecent(lotId, PageRequest.of(0, limit))
                .stream().map(SessionResponse::from).toList();
    }

    public SessionResponse findById(Long sessionId) {
        return SessionResponse.from(getSession(sessionId));
    }

    // ------------------------------------------------------------- 보정
    /**
     * 잘못 인식된 차량번호를 고친다.
     *
     * <p>열린 세션의 번호를 고칠 때는 중복 검사를 다시 해야 한다. 고친 번호가
     * 이미 들어와 있는 차량의 번호일 수 있기 때문이다. 이 검사를 빠뜨리면
     * 부분 유일 인덱스가 터지면서 500 오류가 난다.</p>
     */
    @Transactional
    public SessionResponse correctPlate(Long sessionId, String plateNumber,
                                        String reason) {
        ParkingSession session = getSession(sessionId);
        String normalized = normalizePlate(plateNumber);

        if (session.isOpen() && !normalized.equals(session.getPlateNumber())
                && sessionRepository.existsByLotIdAndPlateNumberAndStatus(
                        session.getLot().getId(), normalized, SessionStatus.OPEN)) {
            throw new BusinessException(ErrorCode.SESSION_ALREADY_OPEN,
                    "그 번호로 이미 입차된 차량이 있습니다: " + normalized);
        }

        session.correctPlateNumber(normalized, reason);
        vehicleRepository.findByPlateNumber(normalized)
                .ifPresent(session::linkVehicle);
        try {
            sessionRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(ErrorCode.SESSION_ALREADY_OPEN,
                    "그 번호로 이미 입차된 차량이 있습니다: " + normalized, ex);
        }
        log.info("번호 수정: session={} -> {} ({})", sessionId, normalized, reason);
        return SessionResponse.from(session);
    }

    // ------------------------------------------------------------- 내부
    private SeasonPass findValidPass(Long lotId, String plateNumber,
                                     OffsetDateTime at) {
        LocalDate date = at.atZoneSameInstant(SEOUL).toLocalDate();
        return passRepository.findValidOn(lotId, plateNumber, date)
                .filter(pass -> pass.getStatus() == PassStatus.ACTIVE)
                .orElse(null);
    }

    private ParkingLot getLot(Long lotId) {
        return lotRepository.findById(lotId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LOT_NOT_FOUND,
                        "주차장을 찾을 수 없습니다. id=" + lotId));
    }

    private ParkingSession getSession(Long sessionId) {
        return sessionRepository.findById(sessionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND,
                        "주차 건을 찾을 수 없습니다. id=" + sessionId));
    }

    private String normalizePlate(String raw) {
        String normalized = PlateNumbers.normalize(raw);
        if (normalized.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_PLATE_NUMBER,
                    "차량번호가 비어 있습니다.");
        }
        return normalized;
    }
}
