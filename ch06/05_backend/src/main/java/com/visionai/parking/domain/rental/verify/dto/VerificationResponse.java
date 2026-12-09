package com.visionai.parking.domain.rental.verify.dto;

import java.time.OffsetDateTime;

import com.visionai.parking.domain.rental.verify.PlateVerification;

/**
 * 확인 요청 응답.
 *
 * @param id              확인 요청 식별자
 * @param contractNo      계약 번호
 * @param handoverType    인수·반납 구분
 * @param reservedPlate   예약 번호
 * @param recognizedPlate 인식 번호
 * @param rawText         OCR 원본
 * @param verdict         판정
 * @param diffSummary     차이 설명
 * @param detectConfidence 탐지 신뢰도
 * @param ocrConfidence   인식 신뢰도
 * @param imagePath       현장 사진 경로
 * @param status          처리 상태
 * @param statusLabel     한글 상태
 * @param createdAt       요청 시각
 * @param decidedAt       처리 시각
 * @param decidedBy       처리자
 */
public record VerificationResponse(Long id, String contractNo, String handoverType,
                                   String reservedPlate, String recognizedPlate,
                                   String rawText, String verdict, String diffSummary,
                                   double detectConfidence, double ocrConfidence,
                                   String imagePath, String status, String statusLabel,
                                   OffsetDateTime createdAt, OffsetDateTime decidedAt,
                                   String decidedBy) {

    public static VerificationResponse of(PlateVerification entity) {
        return new VerificationResponse(entity.getId(),
                entity.getContract().getContractNo(),
                entity.getHandoverType().name(), entity.getReservedPlate(),
                entity.getRecognizedPlate(), entity.getRawText(),
                entity.getVerdict().name(), entity.getDiffSummary(),
                entity.getDetectConfidence(), entity.getOcrConfidence(),
                entity.getImagePath(), entity.getStatus().name(),
                entity.getStatus().label(), entity.getCreatedAt(),
                entity.getDecidedAt(), entity.getDecidedBy());
    }
}
