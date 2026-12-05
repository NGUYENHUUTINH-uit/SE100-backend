package com.se100.se100backend.controller;

import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.report.AlertDeliverySummaryDto;
import com.se100.se100backend.dto.report.EmergencyAlertsReportResponse;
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
import com.se100.se100backend.service.EmergencyAlertReportService;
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

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Chỉ chuyên viên tâm lý xem được báo cáo cảnh báo khẩn cấp (BR-11: quản trị viên không xem dữ liệu khẩn cấp).
 */
@WebMvcTest(EmergencyAlertReportController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class EmergencyAlertReportControllerSecurityTest {

    private static final String URL = "/api/v1/reports/emergency-alerts";

    @Autowired private MockMvc mockMvc;

    @MockitoBean private EmergencyAlertReportService emergencyAlertReportService;
    @MockitoBean private SystemLogService systemLogService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private org.springframework.data.jpa.mapping.JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private RequestPostProcessor as(UserRole role) {
        User user = User.builder().userId(role.ordinal() + 1).username("user_" + role.name().toLowerCase())
                .role(role).status(UserStatus.ACTIVE).build();
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get(URL).param("periodFrom", "2026-12-01").param("periodTo", "2026-12-05"))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"ADMIN", "STUDENT", "CONTACT"})
    void onlyCounselorsCanViewEmergencyReport(UserRole role) throws Exception {
        mockMvc.perform(get(URL).with(as(role)).param("periodFrom", "2026-12-01").param("periodTo", "2026-12-05"))
                .andExpect(status().isForbidden());
    }

    @Test
    void counselorGetsReport() throws Exception {
        when(emergencyAlertReportService.getReport(any(), eq(LocalDate.of(2026, 12, 1)), eq(LocalDate.of(2026, 12, 5))))
                .thenReturn(EmergencyAlertsReportResponse.builder()
                        .totalEvents(6)
                        .alerts(AlertDeliverySummaryDto.builder().totalAlerts(7).failed(2).build())
                        .openEvents(List.of())
                        .build());

        mockMvc.perform(get(URL).with(as(UserRole.COUNSELOR)).param("periodFrom", "2026-12-01").param("periodTo", "2026-12-05"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalEvents").value(6))
                .andExpect(jsonPath("$.data.alerts.failed").value(2));
    }
}
