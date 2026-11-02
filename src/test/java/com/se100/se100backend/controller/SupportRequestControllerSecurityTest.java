package com.se100.se100backend.controller;

import com.se100.se100backend.dto.support.CreateSupportRequest;
import com.se100.se100backend.dto.support.SupportRequestResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.IssueGroup;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.SupportRequestService;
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

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(SupportRequestController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
class SupportRequestControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SupportRequestService supportRequestService;
    @MockitoBean
    private SystemLogService systemLogService;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;
    @MockitoBean
    private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private static final String VALID_BODY = "{\"issueGroup\":\"ACADEMIC\",\"description\":\"Em đang gặp khó khăn trong việc cân bằng học tập và áp lực thi cử\",\"contactPhone\":\"0912345678\"}";

    private static RequestPostProcessor as(UserRole role) {
        User user = User.builder().userId(10).username("student10").role(role).status(UserStatus.ACTIVE).build();
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void studentCanCreateSupportRequest() throws Exception {
        SupportRequestResponse response = SupportRequestResponse.builder()
                .requestId(1)
                .requestCode("YC-20261102-ABC123")
                .issueGroup(IssueGroup.ACADEMIC)
                .status(RequestStatus.PENDING)
                .statusNote("Chưa có chuyên viên tiếp nhận")
                .createdAt(LocalDateTime.now())
                .build();

        when(supportRequestService.createRequest(any(User.class), any(CreateSupportRequest.class)))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/support-requests")
                        .with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.requestCode").value("YC-20261102-ABC123"));
    }

    @Test
    void studentCanListOwnSupportRequests() throws Exception {
        SupportRequestResponse r1 = SupportRequestResponse.builder()
                .requestId(1)
                .requestCode("YC-20261102-ABC123")
                .issueGroup(IssueGroup.ACADEMIC)
                .status(RequestStatus.PENDING)
                .build();

        when(supportRequestService.listMyRequests(any(User.class))).thenReturn(List.of(r1));

        mockMvc.perform(get("/api/v1/support-requests")
                        .with(as(UserRole.STUDENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].requestCode").value("YC-20261102-ABC123"));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = "STUDENT", mode = EnumSource.Mode.EXCLUDE)
    void otherRolesCannotAccessSupportRequests(UserRole role) throws Exception {
        mockMvc.perform(post("/api/v1/support-requests")
                        .with(as(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));

        mockMvc.perform(get("/api/v1/support-requests")
                        .with(as(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));
    }

    @Test
    void unauthenticatedRequestRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/v1/support-requests"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(1002));
    }

    @Test
    void createRequestWithDescriptionTooShortFailsValidation() throws Exception {
        String shortDescBody = "{\"issueGroup\":\"ACADEMIC\",\"description\":\"Quá ngắn\",\"contactPhone\":\"0912345678\"}";

        mockMvc.perform(post("/api/v1/support-requests")
                        .with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shortDescBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1004));
    }
}
