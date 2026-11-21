package com.se100.se100backend.controller;

import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.support.CounselorSupportRequestResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.IssueGroup;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.CounselorSupportRequestService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CounselorSupportRequestController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class CounselorSupportRequestControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CounselorSupportRequestService counselorSupportRequestService;
    @MockitoBean
    private SystemLogService systemLogService;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;
    @MockitoBean
    private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private static RequestPostProcessor as(UserRole role) {
        User user = User.builder()
                .userId(role == UserRole.COUNSELOR ? 10 : 99)
                .username("user_" + role.name().toLowerCase())
                .role(role)
                .status(UserStatus.ACTIVE)
                .build();
        return authentication(new UsernamePasswordAuthenticationToken(
                user,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))
        ));
    }

    private CounselorSupportRequestResponse sampleResponse(RequestStatus status, boolean assigned) {
        return CounselorSupportRequestResponse.builder()
                .requestId(1)
                .requestCode("YC-20261121-ABC123")
                .source(RequestSource.NORMAL)
                .status(status)
                .statusNote(status == RequestStatus.ACKNOWLEDGED
                        ? "Chuyên viên đã tiếp nhận yêu cầu"
                        : "Chưa có chuyên viên tiếp nhận")
                .issueGroup(IssueGroup.ACADEMIC)
                .description("Em gặp khó khăn cân bằng học tập")
                .contactPhone("0901112222")
                .student(CounselorSupportRequestResponse.StudentSummaryDto.builder()
                        .studentId(101)
                        .studentCode("22520001")
                        .fullName("Phạm Minh Đạt")
                        .build())
                .assignedTo(assigned
                        ? CounselorSupportRequestResponse.CounselorSummaryDto.builder()
                                .counselorId(10)
                                .fullName("ThS. Nguyễn Văn Tâm")
                                .build()
                        : null)
                .createdAt(LocalDateTime.now())
                .acknowledgedAt(assigned ? LocalDateTime.now() : null)
                .build();
    }

    @Test
    void unauthenticatedRequestsRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/v1/counselor/support-requests"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(1002));

        mockMvc.perform(post("/api/v1/counselor/support-requests/1/acknowledge"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(1002));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "COUNSELOR", mode = EnumSource.Mode.EXCLUDE)
    void nonCounselorRolesRejectedWith403(UserRole role) throws Exception {
        mockMvc.perform(get("/api/v1/counselor/support-requests").with(as(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));

        mockMvc.perform(get("/api/v1/counselor/support-requests/1").with(as(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));

        mockMvc.perform(post("/api/v1/counselor/support-requests/1/acknowledge").with(as(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));
    }

    @Test
    void counselorCanListSupportRequestsWithFilters() throws Exception {
        when(counselorSupportRequestService.listSupportRequests(
                any(User.class),
                eq(RequestStatus.PENDING),
                eq(IssueGroup.ACADEMIC),
                eq("unassigned"),
                eq("test")))
                .thenReturn(List.of(sampleResponse(RequestStatus.PENDING, false)));

        mockMvc.perform(get("/api/v1/counselor/support-requests")
                        .param("status", "PENDING")
                        .param("assignedScope", "unassigned")
                        .param("issueGroup", "ACADEMIC")
                        .param("keyword", "test")
                        .with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].requestCode").value("YC-20261121-ABC123"));

        verify(counselorSupportRequestService).listSupportRequests(
                any(User.class),
                eq(RequestStatus.PENDING),
                eq(IssueGroup.ACADEMIC),
                eq("unassigned"),
                eq("test")
        );
    }

    @Test
    void counselorCanGetSupportRequestDetail() throws Exception {
        when(counselorSupportRequestService.getSupportRequestDetail(any(User.class), eq(1)))
                .thenReturn(sampleResponse(RequestStatus.PENDING, false));

        mockMvc.perform(get("/api/v1/counselor/support-requests/1")
                        .with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.requestId").value(1));
    }

    @Test
    void counselorCanAcknowledgeSupportRequest() throws Exception {
        when(counselorSupportRequestService.acknowledgeRequest(any(User.class), eq(1)))
                .thenReturn(sampleResponse(RequestStatus.ACKNOWLEDGED, true));

        mockMvc.perform(post("/api/v1/counselor/support-requests/1/acknowledge")
                        .with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.status").value("ACKNOWLEDGED"))
                .andExpect(jsonPath("$.data.assignedTo.counselorId").value(10));
    }

    @Test
    void acknowledgeConflictReturns409WithCode5005() throws Exception {
        when(counselorSupportRequestService.acknowledgeRequest(any(User.class), eq(1)))
                .thenThrow(new AppException(
                        ErrorCode.REQUEST_ALREADY_ACKNOWLEDGED,
                        "Yêu cầu hỗ trợ này đã được chuyên viên ThS. Trần Thị Lan tiếp nhận"));

        mockMvc.perform(post("/api/v1/counselor/support-requests/1/acknowledge")
                        .with(as(UserRole.COUNSELOR)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(5005))
                .andExpect(jsonPath("$.message").value("Yêu cầu hỗ trợ này đã được chuyên viên ThS. Trần Thị Lan tiếp nhận"));
    }

    @Test
    void invalidEnumQueryParamReturns400() throws Exception {
        mockMvc.perform(get("/api/v1/counselor/support-requests")
                        .param("status", "INVALID")
                        .with(as(UserRole.COUNSELOR)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1004));
    }
}
