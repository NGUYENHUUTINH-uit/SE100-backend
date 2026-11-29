package com.se100.se100backend.controller;

import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.supportprofile.StudentActiveSupportProfileResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.StudentSupportProfileService;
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

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StudentSupportProfileController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class StudentSupportProfileControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudentSupportProfileService studentSupportProfileService;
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
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                user,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))
        );
        return authentication(auth);
    }

    @Test
    void getActiveProfile_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/students/support-profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(1002));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "STUDENT", mode = EnumSource.Mode.EXCLUDE)
    void getActiveProfile_nonStudentRole_returns403(UserRole role) throws Exception {
        mockMvc.perform(get("/api/v1/students/support-profile")
                        .with(as(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));
    }

    @Test
    void getActiveProfile_studentRole_returns200() throws Exception {
        StudentActiveSupportProfileResponse resp = StudentActiveSupportProfileResponse.builder()
                .hasActiveProfile(true)
                .profileId(501)
                .counselorName("ThS. Trần Thị Mai")
                .assignedDate("15/10/2026")
                .status("Đang hỗ trợ")
                .guidances(List.of(
                        StudentActiveSupportProfileResponse.CounselorGuidanceDto.builder()
                                .id("gd-1")
                                .sessionTitle("BUỔI 29/11/2026")
                                .isShared(true)
                                .adviceText("Hít thở sâu 4-7-8")
                                .nextAppointmentInfo("07/12/2026 09:00")
                                .build()
                ))
                .build();

        when(studentSupportProfileService.getActiveProfile(any())).thenReturn(resp);

        mockMvc.perform(get("/api/v1/students/support-profile")
                        .with(as(UserRole.STUDENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.hasActiveProfile").value(true))
                .andExpect(jsonPath("$.data.counselorName").value("ThS. Trần Thị Mai"))
                .andExpect(jsonPath("$.data.guidances[0].isShared").value(true));
    }
}
