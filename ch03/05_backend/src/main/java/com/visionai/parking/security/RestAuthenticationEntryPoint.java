package com.visionai.parking.security;

import java.io.IOException;

import com.visionai.parking.common.ErrorCode;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * 인증되지 않은 요청에 JSON 으로 응답한다.
 *
 * <p>기본 동작은 로그인 페이지로 돌려보내는 302 다. REST API 에서는
 * 프런트엔드가 HTML 로그인 화면을 JSON 으로 해석하려다 알 수 없는
 * 오류를 내므로, 401 과 공통 응답 봉투로 바꾼다.</p>
 */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        SecurityResponses.write(response, ErrorCode.UNAUTHORIZED,
                ErrorCode.UNAUTHORIZED.defaultMessage());
    }
}
