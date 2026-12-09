package com.visionai.parking.domain.rental.photo.dto;

import java.time.OffsetDateTime;

import com.visionai.parking.domain.rental.photo.VehiclePhoto;

/**
 * 사진 메타데이터 응답.
 *
 * @param id           사진 식별자
 * @param handoverType 인수·반납 구분
 * @param item         점검 항목
 * @param itemLabel    한글 항목명
 * @param storagePath  저장 경로
 * @param byteSize     파일 크기
 * @param takenAt      촬영 시각
 * @param uploadedBy   업로더
 */
public record PhotoResponse(Long id, String handoverType, String item, String itemLabel,
                            String storagePath, long byteSize, OffsetDateTime takenAt,
                            String uploadedBy) {

    public static PhotoResponse of(VehiclePhoto photo) {
        return new PhotoResponse(photo.getId(), photo.getHandoverType().name(),
                photo.getInspectionItem().name(), photo.getInspectionItem().label(),
                photo.getStoragePath(), photo.getByteSize(), photo.getTakenAt(),
                photo.getUploadedBy());
    }
}
