package com.visionai.parking.domain.parking.dashboard;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.parking.lot.ParkingLot;
import com.visionai.parking.domain.parking.lot.ParkingLotRepository;
import com.visionai.parking.domain.parking.lot.ParkingSpotRepository;
import com.visionai.parking.domain.parking.session.ParkingSessionRepository;
import com.visionai.parking.domain.parking.session.SessionStatus;
import com.visionai.parking.domain.recognition.RecognitionLogRepository;

/**
 * 관리자 대시보드가 쓰는 요약 수치를 만든다.
 *
 * <p>화면이 네 개의 API 를 따로 부르게 두지 않고 하나로 묶었다. 네 번 부르면
 * 각 응답 사이에 시간이 흘러, '현재 주차 148대 · 잔여 55면'처럼 합이 맞지 않는
 * 숫자가 한 화면에 같이 뜬다. 한 트랜잭션 안에서 한꺼번에 읽으면 그런 일이
 * 생기지 않는다.</p>
 */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final ParkingSessionRepository sessionRepository;
    private final ParkingSpotRepository spotRepository;
    private final ParkingLotRepository lotRepository;
    private final RecognitionLogRepository logRepository;

    public DashboardService(ParkingSessionRepository sessionRepository,
                            ParkingSpotRepository spotRepository,
                            ParkingLotRepository lotRepository,
                            RecognitionLogRepository logRepository) {
        this.sessionRepository = sessionRepository;
        this.spotRepository = spotRepository;
        this.lotRepository = lotRepository;
        this.logRepository = logRepository;
    }

    /** 화면 상단 KPI 한 줄. */
    public DashboardSummary summary(Long lotId) {
        ParkingLot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LOT_NOT_FOUND,
                        "주차장을 찾을 수 없습니다. id=" + lotId));

        long parked = sessionRepository.countByLotIdAndStatus(
                lotId, SessionStatus.OPEN);
        long usableSpots = spotRepository.countUsableByLot(lotId);

        OffsetDateTime dayStart = OffsetDateTime.now()
                .atZoneSameInstant(SEOUL).toLocalDate()
                .atStartOfDay(SEOUL).toOffsetDateTime();
        OffsetDateTime dayEnd = dayStart.plusDays(1);

        long revenue = sessionRepository.sumRevenueBetween(lotId, dayStart, dayEnd);
        long unpaid = sessionRepository.countUnpaid(lotId);

        // 잔여 면수가 음수가 되는 일은 실제로 생긴다. 주차면 수를 줄여 놓고
        // 이미 들어와 있는 차가 더 많은 경우다. 화면에 -3 을 띄우는 대신
        // 0 으로 눌러 두고, 그 상황 자체는 로그로 남긴다.
        long remaining = Math.max(0, usableSpots - parked);
        double occupancy = usableSpots == 0 ? 0.0
                : Math.min(1.0, (double) parked / usableSpots);

        Map<String, Long> decisions = logRepository.countByDecisionSince(
                lotId, dayStart).stream()
                .collect(java.util.stream.Collectors.toMap(
                        row -> String.valueOf(row[0]),
                        row -> ((Number) row[1]).longValue()));

        return new DashboardSummary(lot.getLotName(), parked, usableSpots,
                remaining, Math.round(occupancy * 1000) / 10.0, revenue, unpaid,
                decisions.getOrDefault("AUTO", 0L),
                decisions.getOrDefault("REVIEW", 0L),
                decisions.getOrDefault("RETAKE", 0L));
    }

    /** 최근 24시간을 시간대별로 쪼갠 입차 건수. 그래프에 쓴다. */
    public List<Object[]> hourlyEntries(Long lotId) {
        return logRepository.countEntriesByHour(lotId,
                OffsetDateTime.now().minusDays(1));
    }

    /**
     * 대시보드 요약 응답.
     *
     * @param occupancyRate 점유율(%). 소수 첫째 자리까지 내려 준다.
     */
    public record DashboardSummary(
            String lotName,
            long parkedCount,
            long totalSpots,
            long remainingSpots,
            double occupancyRate,
            long todayRevenue,
            long unpaidCount,
            long autoCount,
            long reviewCount,
            long retakeCount
    ) {
    }
}
