package com.visionai.parking.domain.rental.verify;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.domain.rental.RentalErrorCode;
import com.visionai.parking.domain.rental.contract.RentalContract;
import com.visionai.parking.domain.rental.contract.RentalContractService;
import com.visionai.parking.domain.rental.handover.HandoverType;
import com.visionai.parking.domain.rental.match.PlateMatchResult;
import com.visionai.parking.domain.rental.notify.NotificationType;
import com.visionai.parking.domain.rental.notify.RentalNotifier;
import com.visionai.parking.domain.rental.verify.dto.VerificationDecision;
import com.visionai.parking.domain.rental.verify.dto.VerificationResponse;

/**
 * 차량번호 확인 요청 서비스.
 *
 * <p>확인 요청에 판단 근거를 필수로 받는다. 번거로워 보이지만 이유가 있다.
 * 근거 없이 승인만 쌓이면, 나중에 담당자가 "그냥 눌렀다"는 것 외에는 아무것도
 * 알 수 없다. 한 줄이라도 적게 하면 "차대번호 뒤 4자리 일치 확인" 같은 실제
 * 확인 절차가 자리를 잡는다.</p>
 */
@Service
@Transactional(readOnly = true)
public class PlateVerificationService {

    private final PlateVerificationRepository repository;
    private final RentalContractService contractService;
    private final RentalNotifier notifier;

    public PlateVerificationService(PlateVerificationRepository repository,
                                    RentalContractService contractService,
                                    RentalNotifier notifier) {
        this.repository = repository;
        this.contractService = contractService;
        this.notifier = notifier;
    }

    /** 판정이 LIKELY 일 때 인수 처리 흐름에서 불린다. */
    @Transactional
    public PlateVerification open(RentalContract contract, HandoverType type,
                                  PlateMatchResult match, String imagePath) {
        PlateVerification saved = repository.save(
                new PlateVerification(contract, type, match, imagePath));
        notifier.notify(NotificationType.VERIFICATION_REQUESTED,
                contract.getContractNo(), match.diffSummary());
        return saved;
    }

    public List<VerificationResponse> pending() {
        return repository.findByStatusOrderByCreatedAtAsc(VerificationStatus.PENDING)
                .stream().map(VerificationResponse::of).toList();
    }

    public List<VerificationResponse> historyOf(String contractNo) {
        RentalContract contract = contractService.getByNo(contractNo);
        return repository.findByContractIdOrderByCreatedAtDesc(contract.getId())
                .stream().map(VerificationResponse::of).toList();
    }

    public long pendingCount() {
        return repository.countByStatus(VerificationStatus.PENDING);
    }

    /** 계약에 열린 확인 요청이 있으면 인수·반납을 막는다. */
    public boolean hasOpenRequest(Long contractId) {
        return repository.existsByContractIdAndStatus(contractId,
                VerificationStatus.PENDING);
    }

    @Transactional
    public VerificationResponse approve(Long id, VerificationDecision decision) {
        PlateVerification entity = get(id);
        RentalContractService.translate(() -> {
            entity.approve(decision.operator(), decision.note());
            return null;
        });
        entity.getContract().appendNote("번호 확인 승인: " + decision.note());
        return VerificationResponse.of(entity);
    }

    @Transactional
    public VerificationResponse reject(Long id, VerificationDecision decision) {
        PlateVerification entity = get(id);
        RentalContractService.translate(() -> {
            entity.reject(decision.operator(), decision.note());
            return null;
        });
        notifier.notify(NotificationType.PLATE_MISMATCH,
                entity.getContract().getContractNo(),
                "담당자가 다른 차량으로 확정했다: " + decision.note());
        return VerificationResponse.of(entity);
    }

    private PlateVerification get(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new BusinessException(
                        RentalErrorCode.CONTRACT_NOT_FOUND, "확인 요청을 찾을 수 없다: " + id));
    }
}
