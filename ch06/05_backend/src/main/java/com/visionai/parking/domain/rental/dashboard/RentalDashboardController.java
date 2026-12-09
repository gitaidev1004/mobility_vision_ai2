package com.visionai.parking.domain.rental.dashboard;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.rental.contract.ContractStatus;
import com.visionai.parking.domain.rental.contract.RentalContractRepository;
import com.visionai.parking.domain.rental.contract.dto.ContractResponse;
import com.visionai.parking.domain.rental.handover.HandoverEventRepository;
import com.visionai.parking.domain.rental.contract.RentalContractService;
import com.visionai.parking.domain.rental.verify.PlateVerificationService;

/**
 * 관리자 대시보드 API.
 *
 * <p>대시보드에 올릴 숫자를 고르는 기준은 하나다. "지금 사람이 손대야 하는
 * 일이 몇 건인가." 누적 매출이나 총 대여 건수는 보기에는 좋지만 행동을
 * 부르지 않는다. 확인 대기 건수와 연체 건수를 맨 앞에 둔다.</p>
 */
@RestController
@RequestMapping("/api/v1/rental/dashboard")
public class RentalDashboardController {

    private final RentalContractRepository contractRepository;
    private final RentalContractService contractService;
    private final PlateVerificationService verificationService;
    private final HandoverEventRepository handoverRepository;

    public RentalDashboardController(RentalContractRepository contractRepository,
                                     RentalContractService contractService,
                                     PlateVerificationService verificationService,
                                     HandoverEventRepository handoverRepository) {
        this.contractRepository = contractRepository;
        this.contractService = contractService;
        this.verificationService = verificationService;
        this.handoverRepository = handoverRepository;
    }

    @GetMapping("/summary")
    public ApiResponse<Map<String, Object>> summary() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("pendingVerifications", verificationService.pendingCount());
        body.put("overdueContracts", contractService.findOverdue().size());
        body.put("reserved", contractRepository.countByStatus(ContractStatus.RESERVED));
        body.put("pickedUp", contractRepository.countByStatus(ContractStatus.PICKED_UP));
        body.put("returned", contractRepository.countByStatus(ContractStatus.RETURNED));
        body.put("closed", contractRepository.countByStatus(ContractStatus.CLOSED));
        body.put("verdictCounts", verdictCounts());
        return ApiResponse.ok(body);
    }

    /** 판정별 누적 건수. 임계값을 조정할 때 이 분포를 본다. */
    private Map<String, Long> verdictCounts() {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (Object[] row : handoverRepository.countByVerdict()) {
            counts.put(String.valueOf(row[0]), (Long) row[1]);
        }
        return counts;
    }

    /** 오늘 인수 예정 목록. 화면 가운데에 둔다. */
    @GetMapping("/today-pickups")
    public ApiResponse<List<ContractResponse>> todayPickups() {
        return ApiResponse.ok(contractService.findByStatus(ContractStatus.RESERVED));
    }
}
