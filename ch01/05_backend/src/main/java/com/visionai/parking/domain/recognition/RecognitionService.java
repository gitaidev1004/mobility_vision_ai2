package com.visionai.parking.domain.recognition;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.visionai.parking.ai.AiClient;
import com.visionai.parking.ai.AiRecognitionResponse;
import com.visionai.parking.domain.recognition.dto.RecognitionResult;
import com.visionai.parking.domain.vehicle.PlateNumbers;
import com.visionai.parking.domain.vehicle.Vehicle;
import com.visionai.parking.domain.vehicle.VehicleRepository;

/**
 * AI 인식 결과를 업무 데이터와 연결하는 서비스.
 *
 * <p>처리 순서는 다음과 같다.</p>
 * <ol>
 *   <li>AI 추론 서버에 이미지를 보내 결과를 받는다.</li>
 *   <li>인식된 차량번호를 다시 정규화한다(서버 간 규칙 일치 확인).</li>
 *   <li>등록 차량 여부를 조회해 연결한다.</li>
 *   <li>결과를 로그로 남기고 화면용 응답을 만든다.</li>
 * </ol>
 */
@Service
@Transactional(readOnly = true)
public class RecognitionService {

    private static final Logger log = LoggerFactory.getLogger(RecognitionService.class);

    private final AiClient aiClient;
    private final VehicleRepository vehicleRepository;
    private final RecognitionLogRepository logRepository;

    public RecognitionService(AiClient aiClient,
                              VehicleRepository vehicleRepository,
                              RecognitionLogRepository logRepository) {
        this.aiClient = aiClient;
        this.vehicleRepository = vehicleRepository;
        this.logRepository = logRepository;
    }

    /**
     * 차량 이미지를 분석하고 결과를 저장한다.
     *
     * @param file      차량 이미지
     * @param cameraId  카메라 식별자
     * @param eventType ENTRY 또는 EXIT
     */
    @Transactional
    public RecognitionResult recognize(MultipartFile file, String cameraId,
                                       String eventType) {
        AiRecognitionResponse ai = aiClient.recognizePlate(file, cameraId, eventType);
        AiRecognitionResponse.Candidate best = ai.bestCandidate();

        // 업무 서버에서도 한 번 더 정규화한다. 두 서버의 규칙이 어긋나면
        // 여기서 값이 달라지므로 문제를 빨리 발견할 수 있다.
        String plateNumber = PlateNumbers.normalize(ai.plateNumber());

        Vehicle vehicle = plateNumber.isEmpty() ? null
                : vehicleRepository.findByPlateNumber(plateNumber).orElse(null);

        if (!plateNumber.isEmpty() && vehicle == null) {
            log.info("미등록 차량 인식: {} (카메라={})", plateNumber, cameraId);
        }

        RecognitionLog saved = logRepository.save(RecognitionLog.builder()
                .plateNumber(plateNumber.isEmpty() ? null : plateNumber)
                .rawText(best != null ? best.rawText() : "")
                .cameraId(cameraId)
                .eventType(eventType)
                .detectConfidence(best != null ? best.detectConfidence() : 0.0)
                .ocrConfidence(best != null ? best.ocrConfidence() : 0.0)
                .decision(DecisionCode.from(ai.decision()))
                .reason(ai.reason())
                .imagePath(ai.imagePath())
                .elapsedMs(ai.elapsedMs())
                .vehicle(vehicle)
                .build());

        return RecognitionResult.from(saved);
    }

    /** 차량번호별 최근 인식 이력. */
    public List<RecognitionResult> history(String plateNumber) {
        String normalized = PlateNumbers.normalize(plateNumber);
        return logRepository
                .findTop10ByPlateNumberOrderByRecognizedAtDesc(normalized).stream()
                .map(RecognitionResult::from)
                .toList();
    }

    /** 관리자 확인이 필요한 인식 건 목록. */
    public List<RecognitionResult> pendingReviews() {
        return logRepository
                .findByDecisionNotOrderByRecognizedAtDesc(DecisionCode.AUTO).stream()
                .map(RecognitionResult::from)
                .toList();
    }
}
