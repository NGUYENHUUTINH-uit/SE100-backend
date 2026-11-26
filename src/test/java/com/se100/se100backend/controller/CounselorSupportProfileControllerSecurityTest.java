package com.se100.se100backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.supportprofile.CounselorProfileDetailResponse;
import com.se100.se100backend.dto.supportprofile.CounselorProfileListItemResponse;
import com.se100.se100backend.dto.supportprofile.CreateSupportProfileRequest;
import com.se100.se100backend.dto.supportprofile.UpdateSupportProfileStatusRequest;
import com.se100.se100backend.dto.supportprofile.UpdateSupportProfileSummaryRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ProfileStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.CounselorSupportProfileService;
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

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CounselorSupportProfileController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class CounselorSupportProfileControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private CounselorSupportProfileService counselorSupportProfileService;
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
                .userId(role == UserRole.COUNSELOR ? 101 : 201)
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
    void list_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/counselor/profiles"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(1002));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "COUNSELOR", mode = EnumSource.Mode.EXCLUDE)
    void list_nonCounselorRole_returns403(UserRole role) throws Exception {
        mockMvc.perform(get("/api/v1/counselor/profiles")
                        .with(as(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));
    }

    @Test
    void list_counselorRole_returns200() throws Exception {
        CounselorProfileListItemResponse item = CounselorProfileListItemResponse.builder()
                .profileId(501)
                .studentId(201)
                .studentCode("21522648")
                .fullName("Trương Tiến")
                .status(ProfileStatus.IN_PROGRESS)
                .receivedDate(LocalDate.now())
                .build();

        when(counselorSupportProfileService.listProfiles(any(), any(), any()))
                .thenReturn(List.of(item));

        mockMvc.perform(get("/api/v1/counselor/profiles")
                        .with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].studentCode").value("21522648"));
    }

    @Test
    void getDetail_counselorRole_returns200() throws Exception {
        CounselorProfileDetailResponse detail = CounselorProfileDetailResponse.builder()
                .profileId(501)
                .status(ProfileStatus.IN_PROGRESS)
                .receivedDate(LocalDate.now())
                .build();

        when(counselorSupportProfileService.getProfileDetail(any(), eq(501)))
                .thenReturn(detail);

        mockMvc.perform(get("/api/v1/counselor/profiles/501")
                        .with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.profileId").value(501));
    }

    @Test
    void create_counselorRole_returns201() throws Exception {
        CreateSupportProfileRequest req = CreateSupportProfileRequest.builder()
                .studentId(201)
                .summary("Tạo mới hồ sơ hỗ trợ")
                .build();

        CounselorProfileDetailResponse detail = CounselorProfileDetailResponse.builder()
                .profileId(601)
                .status(ProfileStatus.IN_PROGRESS)
                .receivedDate(LocalDate.now())
                .build();

        when(counselorSupportProfileService.createProfile(any(), any()))
                .thenReturn(detail);

        mockMvc.perform(post("/api/v1/counselor/profiles")
                        .with(as(UserRole.COUNSELOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.profileId").value(601));
    }

    @Test
    void updateSummary_counselorRole_returns200() throws Exception {
        UpdateSupportProfileSummaryRequest req = UpdateSupportProfileSummaryRequest.builder()
                .summary("Cập nhật tóm tắt mới")
                .build();

        CounselorProfileDetailResponse detail = CounselorProfileDetailResponse.builder()
                .profileId(501)
                .summary("Cập nhật tóm tắt mới")
                .build();

        when(counselorSupportProfileService.updateSummary(any(), eq(501), any()))
                .thenReturn(detail);

        mockMvc.perform(patch("/api/v1/counselor/profiles/501/summary")
                        .with(as(UserRole.COUNSELOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.summary").value("Cập nhật tóm tắt mới"));
    }

    @Test
    void updateStatus_counselorRole_returns200() throws Exception {
        UpdateSupportProfileStatusRequest req = UpdateSupportProfileStatusRequest.builder()
                .status(ProfileStatus.CLOSED)
                .summary("Đóng hồ sơ")
                .build();

        CounselorProfileDetailResponse detail = CounselorProfileDetailResponse.builder()
                .profileId(501)
                .status(ProfileStatus.CLOSED)
                .summary("Đóng hồ sơ")
                .build();

        when(counselorSupportProfileService.updateStatus(any(), eq(501), any()))
                .thenReturn(detail);

        mockMvc.perform(patch("/api/v1/counselor/profiles/501/status")
                        .with(as(UserRole.COUNSELOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.status").value("CLOSED"));
    }
}
