package com.visionai.parking.security.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 로그인 요청. */
public record LoginRequest(
        @NotBlank(message = "아이디를 입력해 주세요") @Size(max = 50) String loginId,
        @NotBlank(message = "비밀번호를 입력해 주세요") @Size(max = 100) String password) {
}
