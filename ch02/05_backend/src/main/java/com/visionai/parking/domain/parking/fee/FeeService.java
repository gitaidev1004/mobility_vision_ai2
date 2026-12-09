package com.visionai.parking.domain.parking.fee;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.parking.discount.DiscountPolicy;
import com.visionai.parking.domain.parking.discount.DiscountPolicyRepository;
import com.visionai.parking.domain.parking.lot.ParkingLot;
import com.visionai.parking.domain.parking.lot.ParkingLotRepository;

/**
 * 요금 계산을 업무 흐름에 연결하는 서비스.
 *
 * <p>이 클래스가 하는 일은 셋뿐이다. 정책을 읽어 오고, 할인 코드를 값 객체로
 * 바꾸고, 순수 계산기를 부른다. 계산 규칙 자체는 한 줄도 여기 두지 않는다.
 * 규칙이 이 안으로 새어 들어오기 시작하면, 스프링 없이 요금을 시험할 수
 * 있다는 이점이 곧바로 사라진다.</p>
 */
@Service
@Transactional(readOnly = true)
public class FeeService {

    private final FeePolicyRepository feePolicyRepository;
    private final DiscountPolicyRepository discountRepository;
    private final ParkingLotRepository lotRepository;

    public FeeService(FeePolicyRepository feePolicyRepository,
                      DiscountPolicyRepository discountRepository,
                      ParkingLotRepository lotRepository) {
        this.feePolicyRepository = feePolicyRepository;
        this.discountRepository = discountRepository;
        this.lotRepository = lotRepository;
    }

    /** 주차장의 활성 요금 정책을 순수 값 객체로 가져온다. */
    public FeePolicy activePolicy(Long lotId) {
        return feePolicyRepository.findByLotIdAndActiveTrue(lotId)
                .map(FeePolicyEntity::toPolicy)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.FEE_POLICY_NOT_FOUND,
                        "활성 요금 정책이 없습니다. lotId=" + lotId));
    }

    /**
     * 할인 코드 목록을 계산기가 쓰는 값 객체로 바꾼다.
     *
     * <p>없는 코드는 조용히 무시하지 않고 예외를 던진다. 화면에서 오타가 난
     * 쿠폰 코드를 그냥 넘기면, 할인이 안 들어간 채로 결제가 끝나 버린다.
     * 나중에 왜 할인이 안 됐는지 추적할 단서도 남지 않는다.</p>
     */
    public List<AppliedDiscount> resolveDiscounts(Long lotId, List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return List.of();
        }
        List<DiscountPolicy> found = discountRepository
                .findByLotIdAndDiscountCodeInAndActiveTrue(lotId, codes);
        if (found.size() != codes.size()) {
            List<String> known = found.stream()
                    .map(DiscountPolicy::getDiscountCode).toList();
            List<String> missing = new ArrayList<>(codes);
            missing.removeAll(known);
            throw new BusinessException(ErrorCode.DISCOUNT_NOT_FOUND,
                    "적용할 수 없는 할인 코드입니다: " + missing);
        }
        return found.stream().map(DiscountPolicy::toApplied).toList();
    }

    /** 입·출차 시각과 할인 코드로 요금을 계산한다. */
    public FeeBreakdown calculate(Long lotId, OffsetDateTime entryAt,
                                  OffsetDateTime exitAt, List<String> discountCodes,
                                  boolean hasSeasonPass) {
        FeePolicy policy = activePolicy(lotId);
        List<AppliedDiscount> discounts = resolveDiscounts(lotId, discountCodes);
        return ParkingFeeCalculator.calculate(entryAt, exitAt, policy,
                discounts, hasSeasonPass);
    }

    /** 요금 정책을 바꾼다. 기존 정책은 지우지 않고 내린다. */
    @Transactional
    public FeePolicyEntity replacePolicy(Long lotId, String policyName,
                                         FeePolicy policy) {
        ParkingLot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LOT_NOT_FOUND,
                        "주차장을 찾을 수 없습니다. id=" + lotId));

        // 새 정책을 켜기 전에 기존 정책을 먼저 내린다. 순서를 바꾸면 활성
        // 정책이 잠시 두 개가 되어 부분 유일 인덱스가 거부한다.
        feePolicyRepository.findByLotIdAndActiveTrue(lotId)
                .ifPresent(FeePolicyEntity::deactivate);
        feePolicyRepository.flush();

        return feePolicyRepository.save(
                FeePolicyEntity.of(lot, policyName, policy));
    }

    /**
     * 정책을 바꾸기 전에 대표 구간의 금액이 어떻게 달라지는지 미리 보여 준다.
     *
     * <p>요금표를 바꿀 때 가장 많이 놓치는 것이 '짧은 주차'다. 시간당 요금만
     * 보고 올렸다가, 10분 주차 요금이 두 배가 되어 민원이 쏟아지는 일이
     * 흔하다. 대표 구간을 표로 보여 주면 저장 전에 알아챌 수 있다.</p>
     */
    public List<long[]> simulate(FeePolicy policy, int[] minutes) {
        List<long[]> rows = new ArrayList<>();
        for (int value : minutes) {
            long chargeable = Math.max(0, value - policy.freeMinutes());
            rows.add(new long[]{value,
                    ParkingFeeCalculator.grossAmount(chargeable, policy)});
        }
        return rows;
    }
}
