package com.se100.se100backend.controller;

import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.appointment.AppointmentResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.StudentAppointmentService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StudentAppointmentController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class StudentAppointmentSecurityTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private StudentAppointmentService appointmentService;
    @MockitoBean private SystemLogService systemLogService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private static RequestPostProcessor as(UserRole role) {
        User user = User.builder().userId(10).username("u10").role(role).status(UserStatus.ACTIVE).build();
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void studentCanBook() throws Exception {
        when(appointmentService.book(any(), any())).thenReturn(AppointmentResponse.builder().appointmentId(42).build());

        mockMvc.perform(post("/api/v1/students/me/appointments").with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"availabilityId\":5,\"reason\":\"Áp lực thi cử\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.appointmentId").value(42));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"COUNSELOR", "ADMIN", "CONTACT"})
    void onlyStudentsCanBook(UserRole role) throws Exception {
        mockMvc.perform(post("/api/v1/students/me/appointments").with(as(role))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"availabilityId\":5}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void bookRequiresSlot() throws Exception {
        mockMvc.perform(post("/api/v1/students/me/appointments").with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.availabilityId").exists());
    }

    @Test
    void listAcceptsScopeAndRejectsUnknownScope() throws Exception {
        mockMvc.perform(get("/api/v1/students/me/appointments").param("scope", "PAST").with(as(UserRole.STUDENT)))
                .andExpect(status().isOk());
        verify(appointmentService).listMyAppointments(any(), eq(StudentAppointmentService.Scope.PAST));

        mockMvc.perform(get("/api/v1/students/me/appointments").param("scope", "ALL").with(as(UserRole.STUDENT)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void availableSlotsFilterByCounselor() throws Exception {
        mockMvc.perform(get("/api/v1/students/me/appointments/available-slots").param("counselorId", "7").with(as(UserRole.STUDENT)))
                .andExpect(status().isOk());
        verify(appointmentService).findAvailableSlots(any(), eq(7), any(), any());
    }

    @Test
    void studentCanCancel() throws Exception {
        when(appointmentService.cancel(any(), eq(42), any())).thenReturn(AppointmentResponse.builder()
                .appointmentId(42).status(AppointmentStatus.CANCELLED).cancelledReason("Bận thi").build());

        mockMvc.perform(put("/api/v1/students/me/appointments/42/cancel").with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Bận thi\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appointmentId").value(42))
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.cancelledReason").value("Bận thi"));
    }

    @Test
    void cancelRequiresReason() throws Exception {
        mockMvc.perform(put("/api/v1/students/me/appointments/42/cancel").with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.reason").exists());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"COUNSELOR", "ADMIN", "CONTACT"})
    void onlyStudentsCanCancel(UserRole role) throws Exception {
        mockMvc.perform(put("/api/v1/students/me/appointments/42/cancel").with(as(role))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Bận thi\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentCanRequestReschedule() throws Exception {
        when(appointmentService.requestReschedule(any(), eq(42), any())).thenReturn(AppointmentResponse.builder()
                .appointmentId(42).status(AppointmentStatus.RESCHEDULE_REQUESTED).rescheduleNote("Đổi sang thứ 4").build());

        mockMvc.perform(put("/api/v1/students/me/appointments/42/reschedule").with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rescheduleNote\":\"Đổi sang thứ 4\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appointmentId").value(42))
                .andExpect(jsonPath("$.data.status").value("RESCHEDULE_REQUESTED"))
                .andExpect(jsonPath("$.data.rescheduleNote").value("Đổi sang thứ 4"));
    }

    @Test
    void rescheduleRequiresNote() throws Exception {
        mockMvc.perform(put("/api/v1/students/me/appointments/42/reschedule").with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rescheduleNote\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.rescheduleNote").exists());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"COUNSELOR", "ADMIN", "CONTACT"})
    void onlyStudentsCanRequestReschedule(UserRole role) throws Exception {
        mockMvc.perform(put("/api/v1/students/me/appointments/42/reschedule").with(as(role))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rescheduleNote\":\"Đổi ngày\"}"))
                .andExpect(status().isForbidden());
    }
}
