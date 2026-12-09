package com.visionai.parking.config;

import com.visionai.parking.security.AppUserDetailsService;
import com.visionai.parking.security.JwtAuthenticationFilter;
import com.visionai.parking.security.JwtProperties;
import com.visionai.parking.security.JwtTokenProvider;
import com.visionai.parking.security.RestAccessDeniedHandler;
import com.visionai.parking.security.RestAuthenticationEntryPoint;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * 스프링 시큐리티 설정.
 *
 * <p>세션 대신 JWT 를 쓴다. 이 결정은 취향이 아니라 배치 구조 때문이다.
 * 출입구 단말과 관리사무소 PC, 입주민 휴대폰이 같은 API 를 쓰는데,
 * 출입구 단말은 쿠키를 다루지 않는 임베디드 프로그램인 경우가 많다.
 * 세션 쿠키로 통일하면 그 단말 하나 때문에 별도 인증 경로를 또 만들어야
 * 한다.</p>
 *
 * <p>경로 규칙은 '넓게 열고 좁게 막기'가 아니라 그 반대로 적었다.
 * {@code anyRequest().authenticated()} 를 맨 끝에 두어, 새 컨트롤러를
 * 만들고 규칙 추가를 깜빡했을 때 열리는 쪽이 아니라 막히는 쪽으로
 * 기울게 한다.</p>
 */
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
@EnableMethodSecurity           // @PreAuthorize 를 쓰기 위해 켠다
public class SecurityConfig {

    private final JwtProperties jwtProperties;

    public SecurityConfig(JwtProperties jwtProperties) {
        this.jwtProperties = jwtProperties;
    }

    /**
     * 토큰 발급기를 빈으로 등록한다.
     *
     * <p>{@link JwtTokenProvider} 에 {@code @Component} 를 붙이지 않은 것은
     * 의도한 설계다. 그 클래스가 스프링을 모르면 JDK 만으로 시험할 수 있고,
     * 다른 프로젝트에 복사해 쓸 수도 있다. 스프링에 묶는 일은 설정 파일인
     * 여기서 한 번만 한다.</p>
     */
    @Bean
    public JwtTokenProvider jwtTokenProvider() {
        return new JwtTokenProvider(jwtProperties.secret(),
                jwtProperties.accessTtlSeconds(), jwtProperties.issuer());
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        // 비용 계수 10 은 스프링 기본값이다. 로그인 한 번에 수십 밀리초가
        // 걸리게 하여 비밀번호를 통째로 대입해 보는 공격을 느리게 만든다.
        return new BCryptPasswordEncoder(10);
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter(
            JwtTokenProvider provider, AppUserDetailsService userDetailsService) {
        return new JwtAuthenticationFilter(provider, userDetailsService);
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
                                           JwtAuthenticationFilter jwtFilter,
                                           RestAuthenticationEntryPoint entryPoint,
                                           RestAccessDeniedHandler deniedHandler)
            throws Exception {
        http
                // 토큰 인증이라 쿠키를 쓰지 않는다. CSRF 는 쿠키 기반 공격이므로
                // 끄되, 뒤에서 토큰을 쿠키에 담게 되면 반드시 다시 켜야 한다.
                .csrf(csrf -> csrf.disable())
                .cors(cors -> {
                })
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // 로그인과 상태 점검만 열어 둔다
                        .requestMatchers("/api/v1/auth/login", "/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // 출입구 단말이 부르는 입차 확인은 관리직원 권한으로 묶는다
                        .requestMatchers("/api/v1/entries/**").hasAnyRole("STAFF", "ADMIN")
                        // 알림과 승인은 관리사무소 전용
                        .requestMatchers("/api/v1/alerts/**").hasAnyRole("STAFF", "ADMIN")
                        .requestMatchers("/api/v1/visits/*/approve",
                                "/api/v1/visits/*/reject").hasAnyRole("STAFF", "ADMIN")
                        // 계정 관리는 관리자만
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(handler -> handler
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler))
                .addFilterBefore(jwtFilter,
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
