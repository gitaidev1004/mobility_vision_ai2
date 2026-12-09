package com.visionai.parking.domain.rental.handover;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.visionai.parking.ai.AiClient;
import com.visionai.parking.ai.AiMatchResponse;
import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.rental.contract.RentalContractService;
import com.visionai.parking.domain.rental.handover.dto.HandoverRequest;
import com.visionai.parking.domain.rental.handover.dto.HandoverResponse;

/**
 * 인수·반납 API.
 *
 * <p>사진을 올려 한 번에 처리하는 입구와, 이미 인식된 번호로 처리하는 입구를
 * 나누어 둔다. 현장 태블릿은 앞쪽을, 재처리 배치는 뒤쪽을 쓴다.</p>
 */
@RestController
@RequestMapping("/api/v1/rental/contracts/{contractNo}")
public class HandoverController {

    private final HandoverService service;
    private final AiClient aiClient;
    private final RentalContractService contractService;

    public HandoverController(HandoverService service, AiClient aiClient,
                              RentalContractService contractService) {
        this.service = service;
        this.aiClient = aiClient;
        this.contractService = contractService;
    }

    /** 사진을 올려 인수 처리. AI 서버를 거친 뒤 업무 서버가 다시 판정한다. */
    @PostMapping(value = "/pickup", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<HandoverResponse> pickUpWithPhoto(
            @PathVariable String contractNo,
            @RequestPart("request") @Valid HandoverRequest request,
            @RequestPart("image") MultipartFile image) {
        String reserved = contractService.getByNo(contractNo).getReservedPlate();
        AiMatchResponse ai = aiClient.match(reserved, image);
        HandoverResponse response = service.pickUp(contractNo, request, ai.rawText(),
                ai.detectConfidence(), ai.ocrConfidence());
        return ApiResponse.ok(response, response.message());
    }

    /** 번호를 직접 넣어 인수 처리. AI 서버가 멈췄을 때 쓰는 우회로다. */
    @PostMapping("/pickup")
    public ApiResponse<HandoverResponse> pickUp(@PathVariable String contractNo,
                                                @Valid @RequestBody HandoverRequest request) {
        HandoverResponse response = service.pickUp(contractNo, request,
                request.manualPlate(), 1.0, 1.0);
        return ApiResponse.ok(response, response.message());
    }

    /** 확인 요청이 승인된 뒤 인수를 이어서 진행한다. */
    @PostMapping("/pickup/after-approval")
    public ApiResponse<HandoverResponse> pickUpAfterApproval(
            @PathVariable String contractNo, @Valid @RequestBody HandoverRequest request) {
        HandoverResponse response = service.pickUpAfterApproval(contractNo, request,
                request.manualPlate(), 1.0, 1.0);
        return ApiResponse.ok(response, response.message());
    }

    @PostMapping(value = "/return", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<HandoverResponse> returnWithPhoto(
            @PathVariable String contractNo,
            @RequestPart("request") @Valid HandoverRequest request,
            @RequestPart("image") MultipartFile image) {
        String reserved = contractService.getByNo(contractNo).getReservedPlate();
        AiMatchResponse ai = aiClient.match(reserved, image);
        HandoverResponse response = service.giveBack(contractNo, request, ai.rawText(),
                ai.detectConfidence(), ai.ocrConfidence());
        return ApiResponse.ok(response, response.message());
    }

    @PostMapping("/return")
    public ApiResponse<HandoverResponse> giveBack(@PathVariable String contractNo,
                                                  @Valid @RequestBody HandoverRequest request) {
        HandoverResponse response = service.giveBack(contractNo, request,
                request.manualPlate(), 1.0, 1.0);
        return ApiResponse.ok(response, response.message());
    }

    /** 인수·반납 이력. 계약 상세 화면이 부른다. */
    @GetMapping("/handovers")
    public ApiResponse<List<HandoverView>> history(@PathVariable String contractNo) {
        return ApiResponse.ok(service.historyOf(contractNo).stream()
                .map(HandoverView::of).toList());
    }

    /**
     * 이력 한 줄의 표시 모양.
     *
     * @param handoverType    인수·반납 구분
     * @param occurredAt      시각(ISO-8601)
     * @param verdict         그때의 판정
     * @param recognizedPlate 그때 읽은 번호
     * @param detectConfidence 탐지 신뢰도
     * @param ocrConfidence   인식 신뢰도
     * @param manualApproved  사람이 확인해 통과시켰는가
     * @param operator        담당자
     * @param note            판정 사유
     */
    public record HandoverView(String handoverType, String occurredAt, String verdict,
                               String recognizedPlate, double detectConfidence,
                               double ocrConfidence, boolean manualApproved,
                               String operator, String note) {

        static HandoverView of(HandoverEvent event) {
            return new HandoverView(event.getHandoverType().label(),
                    event.getOccurredAt().toString(), event.getMatchVerdict().name(),
                    event.getRecognizedPlate(), event.getDetectConfidence(),
                    event.getOcrConfidence(), event.isManualApproved(),
                    event.getOperator(), event.getNote());
        }
    }
}
