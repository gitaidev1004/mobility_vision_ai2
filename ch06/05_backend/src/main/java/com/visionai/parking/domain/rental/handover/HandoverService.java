package com.visionai.parking.domain.rental.handover;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.domain.rental.RentalErrorCode;
import com.visionai.parking.domain.rental.contract.RentalContract;
import com.visionai.parking.domain.rental.contract.RentalContractService;
import com.visionai.parking.domain.rental.handover.dto.HandoverRequest;
import com.visionai.parking.domain.rental.handover.dto.HandoverResponse;
import com.visionai.parking.domain.rental.match.MatchVerdict;
import com.visionai.parking.domain.rental.match.PlateMatchPolicy;
import com.visionai.parking.domain.rental.match.PlateMatchResult;
import com.visionai.parking.domain.rental.notify.NotificationType;
import com.visionai.parking.domain.rental.notify.RentalNotifier;
import com.visionai.parking.domain.rental.vehicle.VehicleStatus;
import com.visionai.parking.domain.rental.verify.PlateVerification;
import com.visionai.parking.domain.rental.verify.PlateVerificationService;

/**
 * 인수·반납 처리 서비스. 이 장의 업무 흐름이 모이는 자리다.
 *
 * <p>처리 순서를 지키는 것이 전부다. ① 계약 상태를 먼저 본다. ② 번호를 비교한다.
 * ③ 판정에 따라 갈라진다. 순서를 바꿔 번호부터 비교하면, 이미 반납된 계약에
 * 대고 카메라를 들이댄 경우에 "번호 불일치"라는 엉뚱한 메시지가 나간다.
 * 담당자는 차를 다시 확인하느라 시간을 버리고, 진짜 문제(계약이 이미 끝남)는
 * 화면 어디에도 나타나지 않는다.</p>
 */
@Service
@Transactional(readOnly = true)
public class HandoverService {

    private final HandoverEventRepository repository;
    private final RentalContractService contractService;
    private final PlateVerificationService verificationService;
    private final RentalNotifier notifier;
    private final PlateMatchPolicy policy = new PlateMatchPolicy();

    public HandoverService(HandoverEventRepository repository,
                           RentalContractService contractService,
                           PlateVerificationService verificationService,
                           RentalNotifier notifier) {
        this.repository = repository;
        this.contractService = contractService;
        this.verificationService = verificationService;
        this.notifier = notifier;
    }

    /**
     * 차량 인수 처리.
     *
     * @param contractNo       계약 번호
     * @param request          담당자·시각·사진 경로
     * @param rawText          AI 가 읽은 번호(수기 입력이면 null)
     * @param detectConfidence 탐지 신뢰도
     * @param ocrConfidence    인식 신뢰도
     */
    @Transactional
    public HandoverResponse pickUp(String contractNo, HandoverRequest request,
                                   String rawText, double detectConfidence,
                                   double ocrConfidence) {
        RentalContract contract = contractService.getByNo(contractNo);

        // ① 계약 상태를 먼저 본다. 중복 인수는 여기서 끝난다.
        if (!contract.getStatus().canPickUp()) {
            throw new BusinessException(
                    contract.getStatus() == com.visionai.parking.domain.rental.contract
                            .ContractStatus.RESERVED
                            ? RentalErrorCode.CONTRACT_STATE_INVALID
                            : RentalErrorCode.ALREADY_PICKED_UP,
                    contract.getStatus().label() + " 상태의 계약은 인수할 수 없다.");
        }
        if (repository.existsByContractIdAndHandoverType(contract.getId(),
                HandoverType.PICKUP)) {
            throw new BusinessException(RentalErrorCode.ALREADY_PICKED_UP,
                    "이미 인수 이벤트가 기록된 계약이다.");
        }
        if (verificationService.hasOpenRequest(contract.getId())) {
            throw new BusinessException(RentalErrorCode.PLATE_NEEDS_REVIEW,
                    "처리되지 않은 번호 확인 요청이 있다. 먼저 확인을 끝낸다.");
        }

        // ② 번호를 비교한다. 수기 입력이면 사람이 읽은 값으로 비교한다.
        String text = request.manual() ? request.manualPlate() : rawText;
        double detect = request.manual() ? 1.0 : detectConfidence;
        double ocr = request.manual() ? 1.0 : ocrConfidence;
        PlateMatchResult match = policy.judge(contract.getReservedPlate(), text,
                detect, ocr);

        // ③ 판정에 따라 갈라진다.
        return switch (match.verdict()) {
            case EXACT -> completePickUp(contract, request, match, request.manual());
            case LIKELY -> toReview(contract, HandoverType.PICKUP, match, request);
            case MISMATCH -> blockMismatch(contract, match);
            case UNREADABLE -> retake(contract, match);
        };
    }

    /**
     * 확인 요청이 승인된 뒤 담당자가 인수를 이어서 진행한다.
     *
     * <p>이 입구를 따로 두는 이유는, 승인된 건이 자동 처리처럼 보이면 안 되기
     * 때문이다. 이벤트에 "사람이 확인했다"는 표시가 남아야 감사를 할 수 있다.</p>
     */
    @Transactional
    public HandoverResponse pickUpAfterApproval(String contractNo, HandoverRequest request,
                                                String rawText, double detectConfidence,
                                                double ocrConfidence) {
        RentalContract contract = contractService.getByNo(contractNo);
        if (verificationService.hasOpenRequest(contract.getId())) {
            throw new BusinessException(RentalErrorCode.PLATE_NEEDS_REVIEW,
                    "확인 요청이 아직 처리되지 않았다.");
        }
        PlateMatchResult match = policy.judge(contract.getReservedPlate(), rawText,
                detectConfidence, ocrConfidence);
        if (match.verdict() == MatchVerdict.MISMATCH) {
            return blockMismatch(contract, match);
        }
        return completePickUp(contract, request, match, true);
    }

    private HandoverResponse completePickUp(RentalContract contract,
                                            HandoverRequest request,
                                            PlateMatchResult match, boolean manual) {
        OffsetDateTime at = request.occurredAtOrNow();
        RentalContractService.translate(() -> {
            contract.pickUp(at);
            return null;
        });
        contract.getVehicle().changeStatus(VehicleStatus.RENTED);
        HandoverEvent event = repository.save(new HandoverEvent(contract,
                HandoverType.PICKUP, at, match, request.operator(), manual));
        return HandoverResponse.proceeded(event,
                manual ? "담당자 확인으로 인수를 완료했습니다." : "인수를 완료했습니다.");
    }

    /**
     * 차량 반납 처리.
     *
     * <p>반납에서도 번호를 다시 비교한다. 빌려 간 차와 돌아온 차가 같은지는
     * 아무도 확인하지 않는 경우가 많은데, 장기 대여에서는 실제로 다른 차가
     * 들어오는 일이 생긴다.</p>
     */
    @Transactional
    public HandoverResponse giveBack(String contractNo, HandoverRequest request,
                                     String rawText, double detectConfidence,
                                     double ocrConfidence) {
        RentalContract contract = contractService.getByNo(contractNo);
        if (!contract.getStatus().canGiveBack()) {
            throw new BusinessException(
                    contract.getStatus().canPickUp()
                            ? RentalErrorCode.NOT_PICKED_UP_YET
                            : RentalErrorCode.ALREADY_RETURNED,
                    contract.getStatus().label() + " 상태의 계약은 반납할 수 없다.");
        }

        String text = request.manual() ? request.manualPlate() : rawText;
        double detect = request.manual() ? 1.0 : detectConfidence;
        double ocr = request.manual() ? 1.0 : ocrConfidence;
        PlateMatchResult match = policy.judge(contract.getReservedPlate(), text,
                detect, ocr);

        if (match.verdict() == MatchVerdict.MISMATCH) {
            return blockMismatch(contract, match);
        }
        if (match.verdict() == MatchVerdict.LIKELY && !request.manual()) {
            return toReview(contract, HandoverType.RETURN, match, request);
        }

        OffsetDateTime at = request.occurredAtOrNow();
        RentalContractService.translate(() -> {
            contract.giveBack(at);
            return null;
        });
        contract.getVehicle().changeStatus(VehicleStatus.MAINTENANCE);
        if (contract.timeline().overdue()) {
            notifier.notify(NotificationType.OVERDUE, contract.getContractNo(),
                    contract.timeline().overdueMinutes() + "분 연체");
        }
        HandoverEvent event = repository.save(new HandoverEvent(contract,
                HandoverType.RETURN, at, match, request.operator(), request.manual()));
        return HandoverResponse.proceeded(event, "반납을 완료했습니다. 반납 점검을 등록합니다.");
    }

    private HandoverResponse toReview(RentalContract contract, HandoverType type,
                                      PlateMatchResult match, HandoverRequest request) {
        PlateVerification verification = verificationService.open(contract, type, match,
                request.imagePath());
        return new HandoverResponse(contract.getContractNo(), type.name(),
                contract.getStatus().name(), match.verdict().name(),
                match.reservedPlate(), match.recognizedPlate(),
                match.detectConfidence(), match.ocrConfidence(),
                match.diffs().stream().map(diff -> diff.describe()).toList(),
                request.occurredAtOrNow(), HandoverResponse.REVIEW,
                "차량번호가 한 글자 다릅니다. 담당자 확인이 필요합니다.", verification.getId());
    }

    private HandoverResponse blockMismatch(RentalContract contract,
                                           PlateMatchResult match) {
        notifier.notify(NotificationType.PLATE_MISMATCH, contract.getContractNo(),
                match.reason());
        return new HandoverResponse(contract.getContractNo(), HandoverType.PICKUP.name(),
                contract.getStatus().name(), match.verdict().name(),
                match.reservedPlate(), match.recognizedPlate(),
                match.detectConfidence(), match.ocrConfidence(),
                match.diffs().stream().map(diff -> diff.describe()).toList(),
                OffsetDateTime.now(), HandoverResponse.BLOCK,
                "예약 차량번호와 다른 차량입니다. 차량을 다시 확인해 주세요.", null);
    }

    private HandoverResponse retake(RentalContract contract, PlateMatchResult match) {
        return new HandoverResponse(contract.getContractNo(), HandoverType.PICKUP.name(),
                contract.getStatus().name(), match.verdict().name(),
                match.reservedPlate(), match.recognizedPlate(),
                match.detectConfidence(), match.ocrConfidence(), List.of(),
                OffsetDateTime.now(), HandoverResponse.RETAKE,
                "번호판을 읽지 못했습니다. 차량 뒤 3미터 안에서 다시 촬영해 주세요.", null);
    }

    public List<HandoverEvent> historyOf(String contractNo) {
        RentalContract contract = contractService.getByNo(contractNo);
        return repository.findByContractIdOrderByOccurredAtAsc(contract.getId());
    }

    public List<HandoverEvent> manualApprovals() {
        return repository.findManualApprovals();
    }
}
