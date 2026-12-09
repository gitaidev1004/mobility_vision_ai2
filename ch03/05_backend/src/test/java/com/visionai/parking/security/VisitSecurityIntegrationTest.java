package com.visionai.parking.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.visionai.parking.domain.user.UserRole;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithSecurityContext;
import org.springframework.security.test.context.support.WithSecurityContextFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/**
 * 권한별 API 접근 통합 시험.
 *
 * <p>3.6 절의 마지막 조각이다. 단위 시험은 정책 클래스 하나만 보지만,
 * 여기서는 필터 체인과 {@code @PreAuthorize} 와 서비스의 소유권 검사가
 * 실제로 겹쳐 도는지를 본다. 세 겹 중 하나만 살아 있어도 단위 시험은
 * 통과하지만 이 시험은 통과하지 못한다.</p>
 *
 * <p>시험 데이터는 02_seed_data.sql 이 넣어 둔 값을 쓴다. 101동 701호의
 * 예약 번호 1번과 902호의 예약 번호 5번이 들어 있다.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
class VisitSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @WithAnonymousUser
    @DisplayName("토큰 없이 예약 목록을 부르면 401 이다")
    void anonymousRejected() throws Exception {
        mockMvc.perform(get("/api/v1/visits"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @WithAppUser(userId = 1L, role = UserRole.RESIDENT, householdId = 101L)
    @DisplayName("입주민은 자기 세대 예약을 본다")
    void residentReadsOwn() throws Exception {
        mockMvc.perform(get("/api/v1/visits/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.householdId").value(101));
    }

    @Test
    @WithAppUser(userId = 1L, role = UserRole.RESIDENT, householdId = 101L)
    @DisplayName("입주민이 남의 세대 예약 번호를 넣으면 403 이다")
    void residentCannotReadOther() throws Exception {
        mockMvc.perform(get("/api/v1/visits/5"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN_HOUSEHOLD"));
    }

    @Test
    @WithAppUser(userId = 1L, role = UserRole.RESIDENT, householdId = 101L)
    @DisplayName("조회 조건에 남의 세대를 넣어도 자기 세대만 나온다")
    void forgedConditionIsNarrowed() throws Exception {
        mockMvc.perform(get("/api/v1/visits").param("householdId", "902"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.householdId != 101)]").isEmpty());
    }

    @Test
    @WithAppUser(userId = 1L, role = UserRole.RESIDENT, householdId = 101L)
    @DisplayName("입주민은 승인할 수 없다")
    void residentCannotApprove() throws Exception {
        mockMvc.perform(post("/api/v1/visits/1/approve"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithAppUser(userId = 1L, role = UserRole.RESIDENT, householdId = 101L)
    @DisplayName("입주민은 알림 목록을 볼 수 없다")
    void residentCannotSeeAlerts() throws Exception {
        mockMvc.perform(get("/api/v1/alerts"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithAppUser(userId = 9L, role = UserRole.STAFF)
    @DisplayName("관리직원은 모든 세대의 예약을 본다")
    void staffReadsAll() throws Exception {
        mockMvc.perform(get("/api/v1/visits/5"))
                .andExpect(status().isOk());
    }

    @Test
    @WithAppUser(userId = 9L, role = UserRole.STAFF)
    @DisplayName("관리직원은 계정 관리 경로에 들어갈 수 없다")
    void staffCannotManageAccounts() throws Exception {
        mockMvc.perform(get("/api/v1/admin/users"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithAppUser(userId = 3L, role = UserRole.RESIDENT, householdId = 101L)
    @DisplayName("같은 세대여도 신청자가 아니면 취소할 수 없다")
    void sameHouseholdCannotCancelOthers() throws Exception {
        mockMvc.perform(delete("/api/v1/visits/1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN_OWNER"));
    }

    // ------------------------------------------------------------------
    // 토큰을 직접 만들지 않고 인증 주체만 끼워 넣는 시험용 애너테이션.
    // 로그인 과정을 매번 거치면 시험이 느려지고, 여기서 보려는 것은
    // 로그인이 아니라 그 뒤의 권한 판정이다.
    // ------------------------------------------------------------------
    @Retention(RetentionPolicy.RUNTIME)
    @WithSecurityContext(factory = WithAppUserFactory.class)
    @interface WithAppUser {
        long userId();

        UserRole role();

        long householdId() default -1L;
    }

    static class WithAppUserFactory
            implements WithSecurityContextFactory<WithAppUser> {

        @Override
        public SecurityContext createSecurityContext(WithAppUser annotation) {
            Long householdId = annotation.householdId() < 0 ? null
                    : annotation.householdId();
            AppUserDetails user = AppUserDetails.ofToken(annotation.userId(),
                    "test" + annotation.userId(), annotation.role(), householdId);
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(new UsernamePasswordAuthenticationToken(
                    user, null, user.getAuthorities()));
            return context;
        }
    }
}
