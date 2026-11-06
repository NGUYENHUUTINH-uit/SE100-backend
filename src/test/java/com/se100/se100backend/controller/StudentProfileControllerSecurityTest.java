package com.se100.se100backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.profile.StudentProfileResponse;
import com.se100.se100backend.dto.profile.UpdateStudentProfileRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.StudentProfileService;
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
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StudentProfileController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class StudentProfileControllerSecurityTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    @MockitoBean private StudentProfileService studentProfileService;
    @MockitoBean private SystemLogService systemLogService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private static RequestPostProcessor as(UserRole role) {
        User user = User.builder().userId(1).username("21520001").role(role).status(UserStatus.ACTIVE).build();
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void getProfile_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/students/me"))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT"}, mode = EnumSource.Mode.EXCLUDE)
    void getProfile_nonStudent_returns403(UserRole role) throws Exception {
        mockMvc.perform(get("/api/v1/students/me").with(as(role)))
                .andExpect(status().isForbidden());
    }

    @Test
    void getProfile_asStudent_returns200() throws Exception {
        StudentProfileResponse mockResponse = StudentProfileResponse.builder()
                .studentId(1)
                .studentCode("21520001")
                .fullName("Nguyễn Văn A")
                .email("21520001@gm.uit.edu.vn")
                .phoneNumber("+84912345678")
                .build();

        when(studentProfileService.getProfile(any())).thenReturn(mockResponse);

        mockMvc.perform(get("/api/v1/students/me").with(as(UserRole.STUDENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.studentCode").value("21520001"))
                .andExpect(jsonPath("$.data.fullName").value("Nguyễn Văn A"));
    }

    @Test
    void updateProfile_asStudent_returns200() throws Exception {
        UpdateStudentProfileRequest req = UpdateStudentProfileRequest.builder()
                .phoneNumber("0988776655")
                .currentAddress("KTX Khu B")
                .build();

        StudentProfileResponse mockResponse = StudentProfileResponse.builder()
                .studentId(1)
                .studentCode("21520001")
                .phoneNumber("+84988776655")
                .currentAddress("KTX Khu B")
                .build();

        when(studentProfileService.updateProfile(any(), any())).thenReturn(mockResponse);

        mockMvc.perform(put("/api/v1/students/me")
                        .with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.phoneNumber").value("+84988776655"))
                .andExpect(jsonPath("$.data.currentAddress").value("KTX Khu B"));
    }
}
