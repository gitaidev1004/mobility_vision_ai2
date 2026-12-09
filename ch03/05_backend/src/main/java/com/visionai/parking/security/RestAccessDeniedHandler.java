package com.visionai.parking.security;

import java.io.IOException;

import com.visionai.parking.common.ErrorCode;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/**
 * 권한이 모자란 요청에 403 과 JSON 으로 응답한다.
 *
 * <p>거부 사실을 로그로 남긴다. 평소에는 쓸모없어 보이지만, 같은 계정이
 * 짧은 시간에 여러 세대의 예약을 두드리면 이 로그가 유일한 단서가 된다.
 * 다만 요청 본문은 남기지 않는다. 차량번호가 로그 파일로 새어 나간다.</p>
 */
@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    private static final Logger log =
            LoggerFactory.getLogger(RestAccessDeniedHandler.class);

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException ex) throws IOException {
        Object principal = SecurityContextHolder.getContext().getAuthentication() == null
                ? "anonymous"
                : SecurityContextHolder.getContext().getAuthentication().getName();
        log.warn("권한 거부: user={} method={} path={}", principal,
                request.getMethod(), request.getRequestURI());
        SecurityResponses.write(response, ErrorCode.FORBIDDEN_ROLE,
                ErrorCode.FORBIDDEN_ROLE.defaultMessage());
    }
}
