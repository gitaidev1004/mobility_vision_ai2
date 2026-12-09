package com.visionai.parking.domain.recognition.dto;

import java.time.OffsetDateTime;

import com.visionai.parking.domain.recognition.DecisionCode;
import com.visionai.parking.domain.recognition.RecognitionLog;

/**
 * 프런트엔드로 내려보내는 인식 결과 DTO.
 *
 * <p>AI 서버의 응답을 그대로 전달하지 않고, 업무 판단 결과(등록 차량 여부,
 * 차량 식별자)를 더해 화면이 바로 쓸 수 있는 형태로 가공한다.</p>
 */
public record RecognitionResult(
        Long logId,
        String plateNumber,
        String rawText,
        DecisionCode decision,
        String decisionLabel,
        String reason,
        double detectConfidence,
        double ocrConfidence,
        boolean registeredVehicle,
        Long vehicleId,
        String ownerName,
        String imagePath,
        String cameraId,
        String eventType,
        double elapsedMs,
        OffsetDateTime recognizedAt
) {

    /** 저장된 로그 엔티티로부터 응답을 만든다. */
    public static RecognitionResult from(RecognitionLog log) {
        boolean registered = log.getVehicle() != null;
        return new RecognitionResult(
                log.getId(),
                log.getPlateNumber(),
                log.getRawText(),
                log.getDecision(),
                log.getDecision().label(),
                log.getReason(),
                log.getDetectConfidence().doubleValue(),
                log.getOcrConfidence().doubleValue(),
                registered,
                registered ? log.getVehicle().getId() : null,
                registered ? log.getVehicle().getOwnerName() : null,
                log.getImagePath(),
                log.getCameraId(),
                log.getEventType(),
                log.getElapsedMs() != null ? log.getElapsedMs().doubleValue() : 0.0,
                log.getRecognizedAt()
        );
    }
}
