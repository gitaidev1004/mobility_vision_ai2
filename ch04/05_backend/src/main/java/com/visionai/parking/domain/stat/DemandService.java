package com.visionai.parking.domain.stat;

import com.visionai.parking.domain.event.EntryExitEventRepository;
import com.visionai.parking.domain.stat.dto.HourlyDemandResponse;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 시간대별 주차 수요를 집계한다(4.5 (7)).
 *
 * <p>입차 건수만 세면 "언제 사람이 많이 왔나"는 알지만 "언제 가장 붐볐나"는
 * 모른다. 둘은 두어 시간쯤 어긋난다. 아침 8시에 가장 많이 들어오지만 가장
 * 붐비는 시각은 11시다. 들어온 차가 아직 나가지 않았기 때문이다.</p>
 *
 * <p>그래서 입·출차 건수와 함께 순증 누적(재차 대수)을 같이 돌려준다.
 * 증설 판단에 쓰이는 값은 입차 건수가 아니라 이 누적의 최고점이다.</p>
 */
@Service
public class DemandService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final EntryExitEventRepository eventRepository;
    private final HourlyDemandStatRepository statRepository;

    public DemandService(EntryExitEventRepository eventRepository,
                         HourlyDemandStatRepository statRepository) {
        this.eventRepository = eventRepository;
        this.statRepository = statRepository;
    }

    /**
     * 하루치 수요를 원본 이벤트에서 직접 센다.
     *
     * <p>비어 있는 시간대도 0 으로 채워 24칸을 모두 돌려준다. 새벽 3시에
     * 아무도 안 들어왔다는 사실이 차트에서 빠지면, 그래프가 가로로 눌려
     * 오히려 붐비는 것처럼 보인다.</p>
     */
    @Transactional(readOnly = true)
    public List<HourlyDemandResponse> daily(Long lotId, LocalDate date) {
        OffsetDateTime from = date.atStartOfDay(SEOUL).toOffsetDateTime();
        OffsetDateTime to = from.plusDays(1);

        Map<Integer, long[]> buckets = new HashMap<>();
        for (EntryExitEventRepository.HourlyCount row
                : eventRepository.countByHour(lotId, from, to)) {
            buckets.put(row.getHourOfDay(),
                    new long[]{row.getEntryCount(), row.getExitCount()});
        }

        List<HourlyDemandResponse> result = new ArrayList<>(24);
        long parked = 0;
        for (int hour = 0; hour < 24; hour++) {
            long[] counts = buckets.getOrDefault(hour, new long[]{0, 0});
            long net = counts[0] - counts[1];
            parked += net;
            result.add(new HourlyDemandResponse(hour, counts[0], counts[1],
                    net, parked, 0.0));
        }
        return result;
    }

    /**
     * 하루치를 집계 표에 미리 모아 둔다. 자정 뒤 배치가 부른다.
     *
     * <p>같은 날짜를 다시 돌리면 먼저 지우고 새로 넣는다. 미리 모은 값은
     * **언제든 다시 만들 수 있어야** 한다. 한 번 만들면 못 고치는 집계는
     * 원본과 어긋나기 시작한 순간부터 영영 틀린 채로 남는다.</p>
     */
    @Transactional
    public int aggregate(Long lotId, LocalDate date) {
        statRepository.deleteByLotIdAndStatDate(lotId, date);
        int saved = 0;
        for (HourlyDemandResponse row : daily(lotId, date)) {
            HourlyDemandStat stat = new HourlyDemandStat(
                    lotId, date, row.hour(), (int) row.entry(),
                    (int) row.exit());
            stat.applyOccupancy((int) Math.max(0, row.parked()),
                    BigDecimal.valueOf(row.avgRate())
                            .setScale(4, RoundingMode.HALF_UP));
            statRepository.save(stat);
            saved++;
        }
        return saved;
    }

    /**
     * 집계 표와 원본을 대조한다(4.5 (11)).
     *
     * <p>미리 모아 둔 값이 원본과 어긋나는 일은 반드시 생긴다. 집계를 돌린
     * 뒤에 지난 이벤트가 늦게 들어오거나, 배치가 중간에 죽거나 한다. 어긋난
     * 시간대의 번호를 돌려주면 그 시간대만 다시 집계하면 된다.</p>
     *
     * @return 원본과 다른 시간대 목록(비어 있으면 정합)
     */
    @Transactional(readOnly = true)
    public List<Integer> verify(Long lotId, LocalDate date) {
        Map<Integer, HourlyDemandStat> stored = new HashMap<>();
        for (HourlyDemandStat stat
                : statRepository.findByLotIdAndStatDateOrderByHourOfDay(lotId, date)) {
            stored.put(stat.getHourOfDay(), stat);
        }
        List<Integer> broken = new ArrayList<>();
        for (HourlyDemandResponse row : daily(lotId, date)) {
            HourlyDemandStat stat = stored.get(row.hour());
            if (stat == null
                    || stat.getEntryCount() != row.entry()
                    || stat.getExitCount() != row.exit()) {
                broken.add(row.hour());
            }
        }
        return broken;
    }

    /** 가장 붐빈 시각. 증설 판단에 쓰는 단 하나의 숫자다. */
    @Transactional(readOnly = true)
    public HourlyDemandResponse peak(Long lotId, LocalDate date) {
        return daily(lotId, date).stream()
                .max((left, right) -> Long.compare(left.parked(), right.parked()))
                .orElse(new HourlyDemandResponse(0, 0, 0, 0, 0, 0.0));
    }
}
