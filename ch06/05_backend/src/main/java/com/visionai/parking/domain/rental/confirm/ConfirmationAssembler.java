package com.visionai.parking.domain.rental.confirm;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.visionai.parking.domain.rental.contract.RentalContract;
import com.visionai.parking.domain.rental.contract.RentalContractService;
import com.visionai.parking.domain.rental.handover.HandoverEvent;
import com.visionai.parking.domain.rental.handover.HandoverService;
import com.visionai.parking.domain.rental.handover.HandoverType;
import com.visionai.parking.domain.rental.inspection.InspectionService;
import com.visionai.parking.domain.rental.inspection.dto.InspectionDiffResponse;
import com.visionai.parking.domain.rental.inspection.dto.InspectionResponse;
import com.visionai.parking.domain.rental.match.MatchVerdict;

/**
 * 확인서 데이터 조립기.
 *
 * <p>여기저기 흩어진 값을 한 덩어리로 모은다. 모으는 순서가 곧 확인서를 읽는
 * 순서이므로, 코드를 위에서 아래로 읽으면 확인서가 그대로 나온다.</p>
 */
@Service
@Transactional(readOnly = true)
public class ConfirmationAssembler {

    private final RentalContractService contractService;
    private final InspectionService inspectionService;
    private final HandoverService handoverService;

    public ConfirmationAssembler(RentalContractService contractService,
                                 InspectionService inspectionService,
                                 HandoverService handoverService) {
        this.contractService = contractService;
        this.inspectionService = inspectionService;
        this.handoverService = handoverService;
    }

    public HandoverConfirmation assemble(String contractNo) {
        RentalContract contract = contractService.getByNo(contractNo);
        InspectionResponse pickup = inspectionService.find(contractNo, HandoverType.PICKUP);
        InspectionResponse ret = inspectionService.find(contractNo, HandoverType.RETURN);
        InspectionDiffResponse diff = inspectionService.compare(contractNo);

        List<String> damages = diff.changes().stream()
                .filter(change -> "NEW_DAMAGE".equals(change.kind()))
                .map(InspectionDiffResponse.ChangeView::description)
                .toList();

        List<String> notices = new ArrayList<>();
        if (diff.fuelShortage()) {
            notices.add(String.format("연료가 인수 시보다 %d%% 모자란다", -diff.fuelDelta()));
        }
        if (contract.timeline().overdue()) {
            notices.add(String.format("%d분 연체 반납", contract.timeline().overdueMinutes()));
        }
        // 사람이 확인해 통과시킨 건은 확인서에 반드시 남긴다. 나중에 분쟁이 생겼을 때
        // "그때 번호가 한 글자 달랐고 담당자가 확인했다"는 사실이 근거가 된다.
        for (HandoverEvent event : handoverService.historyOf(contractNo)) {
            if (event.isManualApproved() || event.getMatchVerdict() != MatchVerdict.EXACT) {
                notices.add(String.format("%s 시 번호 판정 %s — %s",
                        event.getHandoverType().label(), event.getMatchVerdict(),
                        event.getNote()));
            }
        }

        return new HandoverConfirmation(contract.getContractNo(),
                contract.getCustomer().getName(), contract.getReservedPlate(),
                contract.getVehicle().getModelName(), contract.getRentFrom(),
                contract.getRentTo(), contract.getPickedUpAt(), contract.getReturnedAt(),
                pickup.odometerKm(), ret.odometerKm(), diff.drivenKm(),
                pickup.fuelPercent(), ret.fuelPercent(),
                contract.timeline().overdueMinutes(), damages, notices,
                OffsetDateTime.now());
    }
}
