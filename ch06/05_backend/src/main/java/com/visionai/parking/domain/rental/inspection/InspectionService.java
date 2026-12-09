package com.visionai.parking.domain.rental.inspection;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.domain.rental.RentalErrorCode;
import com.visionai.parking.domain.rental.contract.RentalContract;
import com.visionai.parking.domain.rental.contract.RentalContractService;
import com.visionai.parking.domain.rental.handover.HandoverType;
import com.visionai.parking.domain.rental.inspection.dto.InspectionDiffResponse;
import com.visionai.parking.domain.rental.inspection.dto.InspectionRequest;
import com.visionai.parking.domain.rental.inspection.dto.InspectionResponse;
import com.visionai.parking.domain.rental.notify.NotificationType;
import com.visionai.parking.domain.rental.notify.RentalNotifier;

/**
 * 점검 기록 서비스.
 *
 * <p>반납 점검을 저장할 때 인수 점검과 즉시 비교한다. 저장한 뒤에 따로
 * 비교 API 를 부르게 하면, 담당자가 그 버튼을 누르지 않는 날이 반드시 온다.
 * 주행거리가 줄어든 입력은 저장 자체를 막아야 하므로 비교가 저장보다 먼저다.</p>
 */
@Service
@Transactional(readOnly = true)
public class InspectionService {

    private final InspectionRecordRepository repository;
    private final RentalContractService contractService;
    private final RentalNotifier notifier;

    public InspectionService(InspectionRecordRepository repository,
                             RentalContractService contractService,
                             RentalNotifier notifier) {
        this.repository = repository;
        this.contractService = contractService;
        this.notifier = notifier;
    }

    @Transactional
    public InspectionResponse register(String contractNo, HandoverType type,
                                       InspectionRequest request) {
        RentalContract contract = contractService.getByNo(contractNo);
        if (repository.existsByContractIdAndHandoverType(contract.getId(), type)) {
            throw new BusinessException(RentalErrorCode.INSPECTION_DUPLICATED,
                    type.label() + " 점검 기록이 이미 있다.");
        }
        if (type == HandoverType.RETURN) {
            // 저장 전에 주행거리를 먼저 본다. 저장하고 나서 되돌리는 것보다 낫다.
            InspectionRecord pickup = get(contract.getId(), HandoverType.PICKUP);
            RentalContractService.translate(() -> {
                InspectionComparator.checkOdometer(pickup.getOdometerKm(),
                        request.odometerKm());
                return null;
            });
        }

        InspectionRecord record = new InspectionRecord(contract, type,
                request.odometerKm(), request.fuelPercent(), request.inspector(),
                request.inspectedAtOrNow());
        for (InspectionRequest.Line line : request.lines()) {
            record.addLine(line.item(), line.condition(), line.note(), line.photoCount());
        }

        InspectionSnapshot snapshot = record.toSnapshot();
        if (!snapshot.exteriorComplete()) {
            notifier.notify(NotificationType.INSPECTION_INCOMPLETE, contractNo,
                    "외관 점검 항목이 비어 있다");
        }
        if (!snapshot.photoViolations().isEmpty()) {
            notifier.notify(NotificationType.INSPECTION_INCOMPLETE, contractNo,
                    "손상 기록에 사진이 없는 항목 " + snapshot.photoViolations().size() + "건");
        }

        InspectionRecord saved = repository.save(record);
        if (type == HandoverType.RETURN) {
            contract.getVehicle().updateOdometer(request.odometerKm());
            announceDiff(contract, compare(contractNo));
        }
        return InspectionResponse.of(saved);
    }

    /** 인수 점검과 반납 점검을 비교한다. */
    public InspectionDiffResponse compare(String contractNo) {
        RentalContract contract = contractService.getByNo(contractNo);
        InspectionRecord pickup = get(contract.getId(), HandoverType.PICKUP);
        InspectionRecord ret = get(contract.getId(), HandoverType.RETURN);
        InspectionDiff diff = RentalContractService.translate(() ->
                InspectionComparator.compare(pickup.toSnapshot(), ret.toSnapshot()));
        return InspectionDiffResponse.of(diff);
    }

    private void announceDiff(RentalContract contract, InspectionDiffResponse diff) {
        if (diff.hasNewDamage()) {
            notifier.notify(NotificationType.NEW_DAMAGE, contract.getContractNo(),
                    diff.summary());
        }
        if (diff.fuelShortage()) {
            notifier.notify(NotificationType.FUEL_SHORTAGE, contract.getContractNo(),
                    "연료 " + diff.fuelDelta() + "%");
        }
    }

    public InspectionResponse find(String contractNo, HandoverType type) {
        RentalContract contract = contractService.getByNo(contractNo);
        return InspectionResponse.of(get(contract.getId(), type));
    }

    public List<InspectionResponse> historyOf(String contractNo) {
        RentalContract contract = contractService.getByNo(contractNo);
        return repository.findByContractIdOrderByInspectedAtAsc(contract.getId())
                .stream().map(InspectionResponse::of).toList();
    }

    InspectionRecord get(Long contractId, HandoverType type) {
        return repository.findByContractIdAndHandoverType(contractId, type)
                .orElseThrow(() -> new BusinessException(
                        RentalErrorCode.INSPECTION_NOT_FOUND,
                        type.label() + " 점검 기록이 없다."));
    }
}
