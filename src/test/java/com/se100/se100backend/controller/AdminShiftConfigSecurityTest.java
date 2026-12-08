package com.se100.se100backend.controller;

import com.se100.se100backend.dto.config.AdminConfigResponse;
import com.se100.se100backend.entity.SystemConfig;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.NotifyMethod;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.ServiceHourRepository;
import com.se100.se100backend.repository.SystemConfigRepository;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.AdminConfigService;
import com.se100.se100backend.service.DutyShiftService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AdminDutyShiftController.class, AdminConfigController.class, CounselorDutyShiftController.class, PublicConfigController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
class AdminShiftConfigSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DutyShiftService dutyShiftService;
    @MockitoBean
    private AdminConfigService adminConfigService;
    @MockitoBean
    private SystemConfigRepository systemConfigRepository;
    @MockitoBean
    private ServiceHourRepository serviceHourRepository;
    @MockitoBean
    private SystemLogService systemLogService;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;
    @MockitoBean
    private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private static RequestPostProcessor as(UserRole role) {
        User user = User.builder().userId(7).username("u7").role(role).status(UserStatus.ACTIVE).build();
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void anonymousGets401() throws Exception {
        mockMvc.perform(get("/api/v1/admin/shifts")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/config")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/counselor/shifts/current")).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT", "CONTACT", "COUNSELOR"})
    void nonAdminBlockedFromAdminShiftAndConfigEndpoints(UserRole role) throws Exception {
        mockMvc.perform(get("/api/v1/admin/shifts").with(as(role))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/config").with(as(role))).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT", "CONTACT", "ADMIN"})
    void nonCounselorBlockedFromCounselorShiftEndpoints(UserRole role) throws Exception {
        mockMvc.perform(get("/api/v1/counselor/shifts/current").with(as(role))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/counselor/shifts/me").with(as(role))).andExpect(status().isForbidden());
    }

    @Test
    void adminConfigValidationRejectsThresholdBelowTwo() throws Exception {
        String body = """
                {
                  "unitName": "Test",
                  "emergencyPhone": "115",
                  "notiMethod": "PUSH",
                  "sessionDurationMinutes": 50,
                  "backupEscalationMinutes": 3,
                  "overdueMinutes": 8,
                  "contactResponseDeadlineMinutes": 15,
                  "minAggregationThreshold": 1,
                  "serviceHours": []
                }
                """;
        mockMvc.perform(put("/api/v1/admin/config").with(as(UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.minAggregationThreshold").exists());
    }

    @Test
    void counselorCanReadRuntimeConfigAndAdminCanReadConfig() throws Exception {
        AdminConfigResponse res = AdminConfigResponse.builder()
                .config(AdminConfigResponse.SystemConfigDto.builder()
                        .configId(1)
                        .notiMethod(NotifyMethod.PUSH)
                        .sessionDurationMinutes(50)
                        .backupEscalationMinutes(3)
                        .overdueMinutes(8)
                        .contactResponseDeadlineMinutes(15)
                        .minAggregationThreshold(5)
                        .build())
                .serviceHours(List.of())
                .build();
        when(adminConfigService.getConfig()).thenReturn(res);

        mockMvc.perform(get("/api/v1/counselor/shifts/runtime-config").with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.config.overdueMinutes").value(8));

        mockMvc.perform(get("/api/v1/admin/config").with(as(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.config.backupEscalationMinutes").value(3));
    }

    @Test
    void publicEmergencyHotlineReturns200WithoutAuth() throws Exception {
        when(systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)).thenReturn(java.util.Optional.of(
                SystemConfig.builder().configId(1).unitName("Đơn vị Tâm lý").emergencyPhone("0900000115").build()));

        mockMvc.perform(get("/api/v1/public/emergency-hotline"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unitName").value("Đơn vị Tâm lý"))
                .andExpect(jsonPath("$.data.emergencyPhone").value("0900000115"))
                .andExpect(jsonPath("$.data.fallbackEmergencyPhone").value("115"))
                .andExpect(jsonPath("$.data.serviceHoursDisplay").isNotEmpty());
    }
}
