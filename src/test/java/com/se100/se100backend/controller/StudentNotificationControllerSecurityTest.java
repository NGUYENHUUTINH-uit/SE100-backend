package com.se100.se100backend.controller;

import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.notification.StudentNotificationItemResponse;
import com.se100.se100backend.dto.notification.StudentNotificationsResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.NotificationStatus;
import com.se100.se100backend.enums.NotificationType;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.StudentNotificationService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StudentNotificationController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class StudentNotificationControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudentNotificationService studentNotificationService;
    @MockitoBean
    private SystemLogService systemLogService;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;
    @MockitoBean
    private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private RequestPostProcessor as(UserRole role) {
        User user = User.builder()
                .userId(role == UserRole.STUDENT ? 201 : 101)
                .username("test_" + role.name().toLowerCase())
                .role(role)
                .status(UserStatus.ACTIVE)
                .build();
        return authentication(new UsernamePasswordAuthenticationToken(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void notificationsEndpoints_unauthenticated_return401() throws Exception {
        mockMvc.perform(get("/api/v1/students/me/notifications"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(1002));
        mockMvc.perform(patch("/api/v1/students/me/notifications/1/read"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(1002));
        mockMvc.perform(patch("/api/v1/students/me/notifications/read-all"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(1002));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "STUDENT", mode = EnumSource.Mode.EXCLUDE)
    void notificationsEndpoints_nonStudentRoles_return403(UserRole role) throws Exception {
        mockMvc.perform(get("/api/v1/students/me/notifications").with(as(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));
        mockMvc.perform(patch("/api/v1/students/me/notifications/1/read").with(as(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));
        mockMvc.perform(patch("/api/v1/students/me/notifications/read-all").with(as(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));
    }

    @Test
    void notificationsEndpoints_studentRole_return200() throws Exception {
        StudentNotificationItemResponse item = StudentNotificationItemResponse.builder()
                .notificationId(15)
                .appointmentId(88)
                .type(NotificationType.APPOINTMENT)
                .title("Lịch hẹn tham vấn đã được xác nhận")
                .body("Lịch hẹn lúc 09:00 ngày 10/12/2026 đã được chuyên viên xác nhận.")
                .status(NotificationStatus.SENT)
                .isRead(false)
                .createdAt(LocalDateTime.of(2026, 12, 4, 16, 0))
                .build();
        when(studentNotificationService.listMyNotifications(any()))
                .thenReturn(StudentNotificationsResponse.builder().unreadCount(1).items(List.of(item)).build());
        when(studentNotificationService.markAsRead(any(), eq(15)))
                .thenReturn(StudentNotificationItemResponse.builder()
                        .notificationId(15).appointmentId(88).type(NotificationType.APPOINTMENT)
                        .title("Lịch hẹn tham vấn đã được xác nhận").body("...")
                        .status(NotificationStatus.SENT).isRead(true)
                        .readAt(LocalDateTime.of(2026, 12, 4, 16, 5)).build());

        mockMvc.perform(get("/api/v1/students/me/notifications").with(as(UserRole.STUDENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1))
                .andExpect(jsonPath("$.data.items[0].notificationId").value(15))
                .andExpect(jsonPath("$.data.items[0].isRead").value(false));

        mockMvc.perform(patch("/api/v1/students/me/notifications/15/read").with(as(UserRole.STUDENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isRead").value(true));

        mockMvc.perform(patch("/api/v1/students/me/notifications/read-all").with(as(UserRole.STUDENT)))
                .andExpect(status().isOk());
        verify(studentNotificationService).markAllAsRead(any());
    }
}
