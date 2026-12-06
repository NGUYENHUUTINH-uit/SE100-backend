package com.se100.se100backend.controller;

import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.report.ActiveProfilesReportResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.JwtAccessDeniedHandler;
import com.se100.se100backend.security.JwtAuthenticationEntryPoint;
import com.se100.se100backend.security.JwtAuthenticationFilter;
import com.se100.se100backend.security.JwtTokenProvider;
import com.se100.se100backend.security.SecurityConfig;
import com.se100.se100backend.service.ActiveProfilesReportService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Chỉ chuyên viên xem được báo cáo hồ sơ đang hỗ trợ, và service nhận đúng người đang đăng nhập (FR-50).
 */
@WebMvcTest(ActiveProfilesReportController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class ActiveProfilesReportControllerSecurityTest {

    private static final String URL = "/api/v1/reports/active-profiles";

    @Autowired private MockMvc mockMvc;

    @MockitoBean private ActiveProfilesReportService activeProfilesReportService;
    @MockitoBean private SystemLogService systemLogService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private org.springframework.data.jpa.mapping.JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private RequestPostProcessor as(UserRole role, int userId) {
        User user = User.builder().userId(userId).username("user_" + userId).role(role).status(UserStatus.ACTIVE).build();
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"ADMIN", "STUDENT", "CONTACT"})
    void onlyCounselorsCanViewActiveProfiles(UserRole role) throws Exception {
        mockMvc.perform(get(URL).with(as(role, 9))).andExpect(status().isForbidden());
    }

    @Test
    void counselorGetsOwnReport() throws Exception {
        when(activeProfilesReportService.getReport(argThat(u -> u != null && u.getUserId() == 7)))
                .thenReturn(ActiveProfilesReportResponse.builder().totalActive(3).overdueFollowUps(1).profiles(List.of()).build());

        mockMvc.perform(get(URL).with(as(UserRole.COUNSELOR, 7)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalActive").value(3))
                .andExpect(jsonPath("$.data.overdueFollowUps").value(1));
    }
}
