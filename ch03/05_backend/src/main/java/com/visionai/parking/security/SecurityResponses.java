package com.visionai.parking.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;

import com.visionai.parking.common.ErrorCode;

import jakarta.servlet.http.HttpServletResponse;

/**
 * 시큐리티 필터 단계에서 쓰는 JSON 응답 도우미.
 *
 * <p>필터는 컨트롤러보다 앞에 있어 {@code @RestControllerAdvice} 가 잡아
 * 주지 않는다. 그래서 여기서 직접 적는다. 모양은 ApiResponse 와 같게
 * 맞춰 프런트엔드가 두 가지를 다룰 필요가 없게 한다.</p>
 */
public final class SecurityResponses {

    private SecurityResponses() {
    }

    public static void write(HttpServletResponse response, ErrorCode code,
                             String message) throws IOException {
        response.setStatus(code.status().value());
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(String.format(
                "{\"success\":false,\"data\":null,\"code\":\"%s\","
                        + "\"message\":\"%s\",\"timestamp\":\"%s\"}",
                code.name(), message, OffsetDateTime.now()));
    }
}
