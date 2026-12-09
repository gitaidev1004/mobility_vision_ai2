package com.visionai.parking.domain.rental.photo.dto;

import java.time.OffsetDateTime;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.visionai.parking.domain.rental.handover.HandoverType;
import com.visionai.parking.domain.rental.inspection.InspectionItem;

/**
 * 사진 등록 요청.
 *
 * <p>파일 자체는 저장소(사내 NAS 또는 오브젝트 스토리지)에 먼저 올리고, 그
 * 경로만 이 API 로 보낸다. 업무 서버가 파일을 직접 받으면 큰 파일 하나가
 * 업무 트랜잭션을 길게 붙잡는다.</p>
 *
 * @param handoverType 인수·반납 구분
 * @param item         점검 항목
 * @param storagePath  저장 경로(경로 규칙을 지켜야 한다)
 * @param byteSize     파일 크기
 * @param takenAt      촬영 시각
 * @param uploadedBy   업로더
 */
public record PhotoRegisterRequest(@NotNull HandoverType handoverType,
                                   @NotNull InspectionItem item,
                                   @NotBlank @Size(max = 200) String storagePath,
                                   @Min(1) long byteSize,
                                   OffsetDateTime takenAt,
                                   @NotBlank @Size(max = 40) String uploadedBy) {

    public OffsetDateTime takenAtOrNow() {
        return takenAt != null ? takenAt : OffsetDateTime.now();
    }
}
