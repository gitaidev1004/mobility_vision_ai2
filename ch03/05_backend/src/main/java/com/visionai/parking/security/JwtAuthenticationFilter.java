package com.visionai.parking.security;

import java.io.IOException;
import java.time.Instant;

import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.user.UserRole;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authorization 헤더의 JWT 를 읽어 인증 정보를 채우는 필터.
 *
 * <p>토큰만 보고 인증을 끝낼지, 사용자 테이블을 다시 읽을지는 선택이다.
 * 이 교재는 토큰만 본다. 요청마다 질의가 하나 줄어들고, 출입구 단말처럼
 * 초당 요청이 몰리는 쪽에서 차이가 난다. 대신 '방금 정지시킨 계정이
 * 토큰 만료까지 30분 동안 계속 쓴다'는 틈이 생긴다. 그 틈을 좁히려고
 * 유효 시간을 30분으로 짧게 잡았다.</p>
 *
 * <p>토큰이 잘못됐을 때 바로 401 을 적지 않고 인증을 비우고 넘긴다.
 * 로그인 경로처럼 인증이 필요 없는 요청에도 낡은 토큰이 따라올 수 있는데,
 * 여기서 막아 버리면 로그인을 다시 할 방법이 사라진다.</p>
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log =
            LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String HEADER = "Authorization";
    private static final String PREFIX = "Bearer ";

    private final JwtTokenProvider provider;
    private final AppUserDetailsService userDetailsService;

    public JwtAuthenticationFilter(JwtTokenProvider provider,
                                   AppUserDetailsService userDetailsService) {
        this.provider = provider;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain)
            throws ServletException, IOException {
        String token = resolve(request);
        if (token == null) {
            chain.doFilter(request, response);
            return;
        }

        try {
            JwtTokenProvider.JwtClaims claims = provider.verify(token, Instant.now());
            AppUserDetails user = AppUserDetails.ofToken(
                    claims.userId(), claims.loginId(),
                    UserRole.valueOf(claims.role()), claims.householdId());

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            user, null, user.getAuthorities());
            authentication.setDetails(
                    new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (JwtTokenProvider.JwtException ex) {
            // 만료는 흔한 일이라 info, 서명 불일치는 공격 신호라 warn 으로 나눈다.
            if (ex.getMessage().contains("만료")) {
                log.info("만료된 토큰: {} {}", request.getMethod(), request.getRequestURI());
                SecurityResponses.write(response, ErrorCode.TOKEN_EXPIRED,
                        ErrorCode.TOKEN_EXPIRED.defaultMessage());
                return;
            }
            log.warn("잘못된 토큰({}): {} {}", ex.getMessage(),
                    request.getMethod(), request.getRequestURI());
            SecurityContextHolder.clearContext();
        } catch (IllegalArgumentException ex) {
            log.warn("토큰의 역할 값이 올바르지 않다");
            SecurityContextHolder.clearContext();
        }
        chain.doFilter(request, response);
    }

    private String resolve(HttpServletRequest request) {
        String header = request.getHeader(HEADER);
        if (header == null || !header.startsWith(PREFIX)) {
            return null;
        }
        String value = header.substring(PREFIX.length()).trim();
        return value.isEmpty() ? null : value;
    }
}
