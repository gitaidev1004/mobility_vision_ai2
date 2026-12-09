package com.visionai.parking.security;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.security.dto.LoginRequest;
import com.visionai.parking.security.dto.LoginResponse;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 로그인과 내 정보 조회. */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(authService.login(request), "로그인했습니다.");
    }

    /**
     * 내 정보.
     *
     * <p>새로 고침한 뒤 화면이 메뉴를 다시 그릴 때 쓴다. 토큰은
     * localStorage 에 있어도 그 안의 역할을 화면이 직접 풀어 읽게 하면,
     * 사용자가 값을 고쳐 관리자 메뉴를 띄우는 장난을 치게 된다. 서버에
     * 한 번 물어보는 편이 간단하다.</p>
     */
    @GetMapping("/me")
    public ApiResponse<AppUserDetails> me(
            @AuthenticationPrincipal AppUserDetails user) {
        return ApiResponse.ok(user);
    }
}
