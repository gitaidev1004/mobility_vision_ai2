package com.visionai.parking.domain.parking.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.parking.fee.FeeBreakdown;
import com.visionai.parking.domain.parking.fee.FeeService;
import com.visionai.parking.domain.parking.lot.ParkingLot;
import com.visionai.parking.domain.parking.lot.ParkingLotRepository;
import com.visionai.parking.domain.parking.pass.SeasonPassRepository;
import com.visionai.parking.domain.parking.session.dto.EntryRequest;
import com.visionai.parking.domain.parking.session.dto.ExitRequest;
import com.visionai.parking.domain.parking.session.dto.SessionResponse;
import com.visionai.parking.domain.vehicle.VehicleRepository;

/**
 * 입차·출차 서비스 단위 테스트.
 *
 * <p>저장소를 가짜(mock)로 두어 데이터베이스 없이 업무 규칙만 시험한다.
 * 다만 데이터베이스 제약이 걸리는 상황은 흉내 낼 수밖에 없으므로,
 * {@link DataIntegrityViolationException} 을 일부러 던지게 해서 그 예외가
 * 업무 예외로 바뀌는지 확인한다. 실제 제약이 동작하는지는 통합 테스트와
 * psql 로 따로 확인한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("주차 세션 서비스")
class ParkingSessionServiceTest {

    private static final Long LOT_ID = 1L;
    private static final String PLATE = "12가3456";
    private static final OffsetDateTime ENTRY =
            OffsetDateTime.of(2026, 3, 14, 9, 0, 0, 0, ZoneOffset.ofHours(9));

    @Mock
    private ParkingSessionRepository sessionRepository;
    @Mock
    private ParkingLotRepository lotRepository;
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private SeasonPassRepository passRepository;
    @Mock
    private FeeService feeService;

    @InjectMocks
    private ParkingSessionService sessionService;

    private ParkingLot lot;

    @BeforeEach
    void setUp() {
        lot = ParkingLot.of("LOT-A", "본관 지하주차장", "서울시 강남구", 200);
    }

    @Test
    @DisplayName("입차하면 열린 세션이 만들어진다")
    void 입차_성공() {
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        given(sessionRepository.existsByLotIdAndPlateNumberAndStatus(
                any(), eq(PLATE), eq(SessionStatus.OPEN))).willReturn(false);
        given(vehicleRepository.findByPlateNumber(PLATE))
                .willReturn(Optional.empty());

        SessionResponse response = sessionService.enter(
                new EntryRequest(LOT_ID, PLATE, ENTRY, null, "CAM-IN-01"));

        assertThat(response.plateNumber()).isEqualTo(PLATE);
        assertThat(response.status()).isEqualTo("OPEN");
        verify(sessionRepository).save(any(ParkingSession.class));
    }

    @Test
    @DisplayName("이미 들어와 있는 차량은 입차를 거절한다")
    void 중복_입차_1차방어() {
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        given(sessionRepository.existsByLotIdAndPlateNumberAndStatus(
                any(), eq(PLATE), eq(SessionStatus.OPEN))).willReturn(true);

        assertThatThrownBy(() -> sessionService.enter(
                new EntryRequest(LOT_ID, PLATE, ENTRY, null, "CAM-IN-01")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.SESSION_ALREADY_OPEN);
    }

    @Test
    @DisplayName("동시 요청으로 제약이 터지면 업무 예외로 바꿔 준다")
    void 중복_입차_2차방어() {
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        // 1차 검사는 통과한다. 다른 요청이 그 사이에 저장을 끝낸 상황이다.
        given(sessionRepository.existsByLotIdAndPlateNumberAndStatus(
                any(), eq(PLATE), eq(SessionStatus.OPEN))).willReturn(false);
        given(vehicleRepository.findByPlateNumber(PLATE))
                .willReturn(Optional.empty());
        given(sessionRepository.save(any(ParkingSession.class)))
                .willThrow(new DataIntegrityViolationException(
                        "uk_session_open_plate"));

        assertThatThrownBy(() -> sessionService.enter(
                new EntryRequest(LOT_ID, PLATE, ENTRY, null, "CAM-IN-01")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.SESSION_ALREADY_OPEN);
    }

    @Test
    @DisplayName("출차하면 요금이 확정되고 세션이 닫힌다")
    void 출차_성공() {
        ParkingSession session = ParkingSession.open(lot, PLATE, null, ENTRY, null);
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        given(sessionRepository.findByLotIdAndPlateNumberAndStatus(
                any(), eq(PLATE), eq(SessionStatus.OPEN)))
                .willReturn(Optional.of(session));
        given(passRepository.findValidOn(any(), eq(PLATE), any()))
                .willReturn(Optional.empty());
        given(feeService.calculate(any(), any(), any(), any(), anyBoolean()))
                .willReturn(new FeeBreakdown(120, 10, 110, 1,
                        5000, 0, 5000, false, List.of()));

        SessionResponse response = sessionService.exit(new ExitRequest(
                LOT_ID, PLATE, ENTRY.plusHours(2), List.of(), null,
                "CAM-OUT-01", false));

        assertThat(response.status()).isEqualTo("CLOSED");
        assertThat(response.finalAmount()).isEqualTo(5000);
        assertThat(response.paymentStatus()).isEqualTo("UNPAID");
    }

    @Test
    @DisplayName("정기권 차량은 면제 상태로 닫힌다")
    void 정기권_면제() {
        ParkingSession session = ParkingSession.open(lot, PLATE, null, ENTRY, null);
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        given(sessionRepository.findByLotIdAndPlateNumberAndStatus(
                any(), eq(PLATE), eq(SessionStatus.OPEN)))
                .willReturn(Optional.of(session));
        given(feeService.calculate(any(), any(), any(), any(), anyBoolean()))
                .willReturn(FeeBreakdown.exempt(120));

        SessionResponse response = sessionService.exit(new ExitRequest(
                LOT_ID, PLATE, ENTRY.plusHours(2), List.of(), null,
                "CAM-OUT-01", false));

        assertThat(response.finalAmount()).isZero();
        assertThat(response.paymentStatus()).isEqualTo("EXEMPTED");
    }

    @Test
    @DisplayName("입차 기록이 없으면 무인 출구에서만 복구 세션을 만든다")
    void 입차기록_없음() {
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        given(sessionRepository.findByLotIdAndPlateNumberAndStatus(
                any(), eq(PLATE), eq(SessionStatus.OPEN)))
                .willReturn(Optional.empty());

        // allowMissingEntry = false : 요원이 확인해야 하므로 예외를 던진다.
        assertThatThrownBy(() -> sessionService.exit(new ExitRequest(
                LOT_ID, PLATE, ENTRY.plusHours(2), List.of(), null,
                "CAM-OUT-01", false)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
    }

    @Test
    @DisplayName("출차 시각이 입차보다 빠르면 거절한다")
    void 시각_역전() {
        ParkingSession session = ParkingSession.open(lot, PLATE, null, ENTRY, null);
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        given(sessionRepository.findByLotIdAndPlateNumberAndStatus(
                any(), eq(PLATE), eq(SessionStatus.OPEN)))
                .willReturn(Optional.of(session));

        assertThatThrownBy(() -> sessionService.exit(new ExitRequest(
                LOT_ID, PLATE, ENTRY.minusMinutes(30), List.of(), null,
                "CAM-OUT-01", false)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.INVALID_EXIT_TIME);
    }

    @Test
    @DisplayName("번호를 고치면 수정 표시가 남는다")
    void 번호_수정() {
        ParkingSession session = ParkingSession.open(lot, "11가1111", null,
                ENTRY, null);
        given(sessionRepository.findById(anyLong()))
                .willReturn(Optional.of(session));
        given(sessionRepository.existsByLotIdAndPlateNumberAndStatus(
                any(), anyString(), eq(SessionStatus.OPEN))).willReturn(false);
        given(vehicleRepository.findByPlateNumber(PLATE))
                .willReturn(Optional.empty());

        SessionResponse response = sessionService.correctPlate(
                1L, PLATE, "야간 인식 오류 — 입구 녹화 확인");

        assertThat(response.plateNumber()).isEqualTo(PLATE);
        assertThat(response.plateCorrected()).isTrue();
    }
}
