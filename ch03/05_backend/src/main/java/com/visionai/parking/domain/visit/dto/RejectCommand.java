package com.visionai.parking.domain.visit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 반려 요청.
 *
 * <p>사유를 필수로 받는다. 선택으로 두면 아무도 적지 않고, 입주민은
 * "반려되었습니다" 한 줄만 보고 관리사무소에 전화를 건다. 그 전화를
 * 받는 사람도 왜 반려됐는지 모른다.</p>
 */
public record RejectCommand(
        @NotBlank(message = "반려 사유를 입력해 주세요")
        @Size(max = 200) String reason) {
}
