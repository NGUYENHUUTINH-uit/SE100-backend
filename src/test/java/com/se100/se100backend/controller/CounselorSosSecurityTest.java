package com.se100.se100backend.controller;

import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.sos.CounselorSosResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.CounselorSosService;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CounselorSosController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class CounselorSosSecurityTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private CounselorSosService sosService;
    @MockitoBean private SystemLogService systemLogService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private static RequestPostProcessor as(UserRole role) {
        User user = User.builder().userId(7).username("u7").role(role).status(UserStatus.ACTIVE).build();
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void counselorCanAcknowledge() throws Exception {
        when(sosService.acknowledge(any(), eq(5))).thenReturn(CounselorSosResponse.builder().requestId(5).assignedToMe(true).build());

        mockMvc.perform(post("/api/v1/counselor/sos/5/acknowledge").with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignedToMe").value(true));
    }

    @Test
    void alreadyAcknowledgedIsConflict() throws Exception {
        when(sosService.acknowledge(any(), eq(5)))
                .thenThrow(new AppException(ErrorCode.REQUEST_ALREADY_ACKNOWLEDGED, "Sự kiện SOS đã được chuyên viên ThS. Bình tiếp nhận"));

        mockMvc.perform(post("/api/v1/counselor/sos/5/acknowledge").with(as(UserRole.COUNSELOR)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(5005));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT", "ADMIN", "CONTACT"})
    void otherRolesForbidden(UserRole role) throws Exception {
        mockMvc.perform(get("/api/v1/counselor/sos").with(as(role))).andExpect(status().isForbidden());
    }

    @Test
    void anonymousUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/counselor/sos")).andExpect(status().isUnauthorized());
    }

    @Test
    void closeWithoutResolutionIsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/counselor/sos/5/close").with(as(UserRole.COUNSELOR))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"resolutionNote\":\"  \"}"))
                .andExpect(status().isBadRequest());
        verify(sosService, never()).close(any(), any(), any());
    }

    @Test
    void notAssigneeIsForbiddenWithCode() throws Exception {
        when(sosService.logStudentCall(any(), eq(5), any())).thenThrow(new AppException(ErrorCode.SOS_NOT_ASSIGNEE));

        mockMvc.perform(post("/api/v1/counselor/sos/5/calls").with(as(UserRole.COUNSELOR))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"result\":\"ANSWERED\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(5010));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT", "ADMIN", "CONTACT"})
    void otherRolesCannotClose(UserRole role) throws Exception {
        mockMvc.perform(post("/api/v1/counselor/sos/5/close").with(as(role))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"resolutionNote\":\"x\"}"))
                .andExpect(status().isForbidden());
    }
}
