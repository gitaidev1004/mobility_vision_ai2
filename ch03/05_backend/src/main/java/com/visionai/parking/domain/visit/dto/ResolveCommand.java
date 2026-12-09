package com.visionai.parking.domain.visit.dto;

import jakarta.validation.constraints.Size;

/** 알림 확인 처리 요청. */
public record ResolveCommand(@Size(max = 200) String note) {
}
