package com.visionai.parking.domain.parking.pass;

import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.parking.lot.ParkingLot;
import com.visionai.parking.domain.parking.lot.ParkingLotRepository;
import com.visionai.parking.domain.vehicle.PlateNumbers;

/**
 * 정기권 업무 서비스.
 *
 * <p>정기권에서 가장 자주 터지는 사고는 '기간이 겹친 두 장'이다. 3월 정기권을
 * 연장하려다 새로 발급해 3월 15일부터 4월 15일짜리가 한 장 더 생기면, 출차
 * 시 어느 정기권으로 면제했는지 설명할 수 없고 환불 계산도 꼬인다.</p>
 *
 * <p>그래서 두 겹으로 막는다. 여기서 먼저 겹치는 정기권을 찾아 어느 것과
 * 겹쳤는지 알려 주고, 동시 요청은 DB 의 배타 제약이 막는다.</p>
 */
@Service
@Transactional(readOnly = true)
public class SeasonPassService {

    private static final Logger log =
            LoggerFactory.getLogger(SeasonPassService.class);

    private final SeasonPassRepository passRepository;
    private final ParkingLotRepository lotRepository;

    public SeasonPassService(SeasonPassRepository passRepository,
                             ParkingLotRepository lotRepository) {
        this.passRepository = passRepository;
        this.lotRepository = lotRepository;
    }

    /** 정기권을 발급한다. */
    @Transactional
    public SeasonPass issue(Long lotId, String plateNumber, String holderName,
                            LocalDate startsOn, LocalDate endsOn, int price) {
        ParkingLot lot = getLot(lotId);
        String normalized = PlateNumbers.normalize(plateNumber);
        if (!PlateNumbers.isValid(normalized)) {
            throw new BusinessException(ErrorCode.INVALID_PLATE_NUMBER,
                    "차량번호 형식이 올바르지 않습니다: " + plateNumber);
        }
        if (endsOn.isBefore(startsOn)) {
            throw new BusinessException(ErrorCode.INVALID_PASS_PERIOD,
                    "종료일이 시작일보다 빠릅니다.");
        }
        ensureNoOverlap(lotId, normalized, startsOn, endsOn, null);

        SeasonPass pass = SeasonPass.of(lot, normalized, holderName,
                startsOn, endsOn, price);
        try {
            passRepository.save(pass);
            passRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(ErrorCode.PASS_PERIOD_OVERLAP,
                    "같은 차량의 정기권 기간이 겹칩니다: " + normalized, ex);
        }
        log.info("정기권 발급: lot={} plate={} {}~{}", lotId, normalized,
                startsOn, endsOn);
        return pass;
    }

    /** 기간을 연장한다. 새로 발급하지 않고 기존 정기권을 늘린다. */
    @Transactional
    public SeasonPass extend(Long passId, LocalDate newEndsOn) {
        SeasonPass pass = getPass(passId);
        ensureNoOverlap(pass.getLot().getId(), pass.getPlateNumber(),
                pass.getStartsOn(), newEndsOn, pass.getId());
        pass.extendTo(newEndsOn);
        try {
            passRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(ErrorCode.PASS_PERIOD_OVERLAP,
                    "연장 기간이 다른 정기권과 겹칩니다.", ex);
        }
        return pass;
    }

    @Transactional
    public void cancel(Long passId, String reason) {
        getPass(passId).cancel(reason);
    }

    /**
     * 기간이 지난 정기권을 만료 처리한다. 하루 한 번 돌리는 배치가 부른다.
     *
     * <p>상태를 실제로 바꿔 두지 않으면, 배타 제약이 ACTIVE 행만 보기 때문에
     * 작년 정기권이 계속 자리를 차지해 같은 차량의 새 정기권을 등록할 수
     * 없다. 조회할 때 날짜로 거르는 것만으로는 부족한 이유가 이것이다.</p>
     */
    @Transactional
    public int expireOutdated(LocalDate today) {
        List<SeasonPass> targets = passRepository.findExpirable(today);
        int changed = 0;
        for (SeasonPass pass : targets) {
            if (pass.expireIfPast(today)) {
                changed++;
            }
        }
        if (changed > 0) {
            log.info("정기권 만료 처리: {}건", changed);
        }
        return changed;
    }

    public List<SeasonPass> listOf(Long lotId) {
        return passRepository.findByLotIdOrderByEndsOnDesc(lotId);
    }

    /** 특정 날짜에 유효한 정기권이 있는지 본다. */
    public boolean hasValidPass(Long lotId, String plateNumber, LocalDate date) {
        return passRepository.findValidOn(lotId,
                PlateNumbers.normalize(plateNumber), date).isPresent();
    }

    private void ensureNoOverlap(Long lotId, String plateNumber,
                                 LocalDate startsOn, LocalDate endsOn,
                                 Long excludeId) {
        List<SeasonPass> overlapping = passRepository.findOverlapping(
                lotId, plateNumber, startsOn, endsOn, excludeId);
        if (!overlapping.isEmpty()) {
            SeasonPass other = overlapping.get(0);
            throw new BusinessException(ErrorCode.PASS_PERIOD_OVERLAP,
                    String.format("기존 정기권(%s~%s)과 기간이 겹칩니다.",
                            other.getStartsOn(), other.getEndsOn()));
        }
    }

    private SeasonPass getPass(Long passId) {
        return passRepository.findById(passId)
                .orElseThrow(() -> new BusinessException(ErrorCode.VEHICLE_NOT_FOUND,
                        "정기권을 찾을 수 없습니다. id=" + passId));
    }

    private ParkingLot getLot(Long lotId) {
        return lotRepository.findById(lotId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LOT_NOT_FOUND,
                        "주차장을 찾을 수 없습니다. id=" + lotId));
    }
}
