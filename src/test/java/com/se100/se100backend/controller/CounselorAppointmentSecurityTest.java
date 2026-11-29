package com.se100.se100backend.controller;

import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.appointment.CounselorAppointmentResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.JwtAccessDeniedHandler;
import com.se100.se100backend.security.JwtAuthenticationEntryPoint;
import com.se100.se100backend.security.JwtAuthenticationFilter;
import com.se100.se100backend.security.JwtTokenProvider;
import com.se100.se100backend.security.SecurityConfig;
import com.se100.se100backend.service.CounselorAppointmentService;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CounselorAppointmentController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class CounselorAppointmentSecurityTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private CounselorAppointmentService appointmentService;
    @MockitoBean private SystemLogService systemLogService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private static RequestPostProcessor as(UserRole role) {
        User user = User.builder().userId(7).username("c7").role(role).status(UserStatus.ACTIVE).build();
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void counselorCanListAndActOnAppointments() throws Exception {
        CounselorAppointmentResponse item = CounselorAppointmentResponse.builder()
                .appointmentId(100)
                .status(AppointmentStatus.CONFIRMED)
                .substituteForMe(true)
                .needsSessionNote(false)
                .build();

        when(appointmentService.listMyAppointments(any(), eq(AppointmentStatus.PENDING))).thenReturn(List.of(item));
        mockMvc.perform(get("/api/v1/counselor/appointments").param("status", "PENDING").with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].appointmentId").value(100))
                .andExpect(jsonPath("$.data[0].isSubstituteForMe").value(true));

        when(appointmentService.confirm(any(), eq(100))).thenReturn(item);
        mockMvc.perform(put("/api/v1/counselor/appointments/100/confirm").with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        when(appointmentService.keep(any(), eq(100))).thenReturn(item);
        mockMvc.perform(put("/api/v1/counselor/appointments/100/keep").with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appointmentId").value(100));

        CounselorAppointmentResponse rejected = CounselorAppointmentResponse.builder()
                .appointmentId(100).status(AppointmentStatus.CANCELLED).cancelledReason("Bận đột xuất").build();
        when(appointmentService.reject(any(), eq(100), any())).thenReturn(rejected);
        mockMvc.perform(put("/api/v1/counselor/appointments/100/reject").with(as(UserRole.COUNSELOR))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Bận đột xuất\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        CounselorAppointmentResponse noShow = CounselorAppointmentResponse.builder()
                .appointmentId(100).status(AppointmentStatus.NO_SHOW).build();
        when(appointmentService.markNoShow(any(), eq(100))).thenReturn(noShow);
        mockMvc.perform(put("/api/v1/counselor/appointments/100/no-show").with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("NO_SHOW"));

        verify(appointmentService).listMyAppointments(any(), eq(AppointmentStatus.PENDING));
    }

    @Test
    void rejectRequiresReason() throws Exception {
        mockMvc.perform(put("/api/v1/counselor/appointments/100/reject").with(as(UserRole.COUNSELOR))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.reason").exists());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT", "ADMIN", "CONTACT"})
    void nonCounselorsAreForbidden(UserRole role) throws Exception {
        mockMvc.perform(get("/api/v1/counselor/appointments").with(as(role)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/counselor/appointments/100/confirm").with(as(role)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/counselor/appointments/100/keep").with(as(role)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/counselor/appointments/100/reject").with(as(role))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Lý do\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/counselor/appointments/100/no-show").with(as(role)))
                .andExpect(status().isForbidden());
    }
}
