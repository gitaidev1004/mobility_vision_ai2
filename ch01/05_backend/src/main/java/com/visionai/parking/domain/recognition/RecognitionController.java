package com.visionai.parking.domain.recognition;

import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.recognition.dto.RecognitionResult;

/**
 * 차량번호 인식 REST API.
 *
 * <p>프런트엔드는 이 API만 호출하면 된다. AI 서버 주소를 화면에서 알 필요가
 * 없으므로, 모델 교체나 서버 이전이 화면에 영향을 주지 않는다.</p>
 */
@RestController
@RequestMapping("/api/v1/recognitions")
public class RecognitionController {

    private final RecognitionService recognitionService;

    public RecognitionController(RecognitionService recognitionService) {
        this.recognitionService = recognitionService;
    }

    /** 차량 이미지 업로드 및 인식 요청. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<RecognitionResult> recognize(
            @RequestPart("file") MultipartFile file,
            @RequestParam(defaultValue = "CAM-01") String cameraId,
            @RequestParam(defaultValue = "ENTRY") String eventType) {
        RecognitionResult result =
                recognitionService.recognize(file, cameraId, eventType.toUpperCase());
        return ApiResponse.ok(result, result.decisionLabel());
    }

    /** 차량번호별 최근 인식 이력 조회. */
    @GetMapping("/history/{plateNumber}")
    public ApiResponse<List<RecognitionResult>> history(
            @PathVariable String plateNumber) {
        return ApiResponse.ok(recognitionService.history(plateNumber));
    }

    /** 관리자 확인이 필요한 인식 건 조회. */
    @GetMapping("/reviews")
    public ApiResponse<List<RecognitionResult>> reviews() {
        return ApiResponse.ok(recognitionService.pendingReviews());
    }
}
