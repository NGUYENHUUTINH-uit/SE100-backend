package com.se100.se100backend.controller;

import com.se100.se100backend.dto.sos.SosResponse;
import com.se100.se100backend.dto.sos.TriggerSosRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.SosService;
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
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SosController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
class SosControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SosService sosService;
    @MockitoBean
    private SystemLogService systemLogService;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;
    @MockitoBean
    private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private static final String VALID_TRIGGER_BODY = """
            {
                \"idempotencyKey\": \"550e8400-e29b-41d4-a716-446655440000\",
                \"latitude\": 10.8700,
                \"longitude\": 106.8030
            }
            """;

    private static RequestPostProcessor as(UserRole role) {
        User user = User.builder().userId(10).username("student10").role(role).status(UserStatus.ACTIVE).build();
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void studentCanTriggerSos() throws Exception {
        SosResponse response = SosResponse.builder()
                .requestId(1)
                .requestCode("SOS-20261103-ABC123")
                .status(RequestStatus.PENDING)
                .source(RequestSource.STUDENT_SOS)
                .latitude(10.8700)
                .longitude(106.8030)
                .createdAt(LocalDateTime.now())
                .primaryContactName("Nguyễn Văn B")
                .primaryContactPhone("0987654321")
                .build();

        when(sosService.triggerSos(any(User.class), any(TriggerSosRequest.class)))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/sos/trigger")
                        .with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_TRIGGER_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.requestCode").value("SOS-20261103-ABC123"))
                .andExpect(jsonPath("$.data.primaryContactName").value("Nguyễn Văn B"));
    }

    @Test
    void studentCanGetActiveSos() throws Exception {
        SosResponse response = SosResponse.builder()
                .requestId(1)
                .requestCode("SOS-20261103-ABC123")
                .status(RequestStatus.PENDING)
                .source(RequestSource.STUDENT_SOS)
                .createdAt(LocalDateTime.now())
                .build();

        when(sosService.getActiveSos(any(User.class))).thenReturn(response);

        mockMvc.perform(get("/api/v1/sos/active")
                        .with(as(UserRole.STUDENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.requestCode").value("SOS-20261103-ABC123"));
    }

    @Test
    void studentCanCancelActiveSos() throws Exception {
        SosResponse response = SosResponse.builder()
                .requestId(1)
                .requestCode("SOS-20261103-ABC123")
                .status(RequestStatus.CLOSED)
                .source(RequestSource.STUDENT_SOS)
                .build();

        when(sosService.cancelActiveSos(any(User.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/sos/cancel")
                        .with(as(UserRole.STUDENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("Đã hủy cảnh báo SOS thành công"));
    }

    @Test
    void unauthenticatedCannotCancelActiveSos() throws Exception {
        mockMvc.perform(post("/api/v1/sos/cancel"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(1002));
    }

    @Test
    void unauthenticatedCannotTriggerSos() throws Exception {
        mockMvc.perform(post("/api/v1/sos/trigger")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_TRIGGER_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(1002));
    }

    @Test
    void unauthenticatedCannotGetActiveSos() throws Exception {
        mockMvc.perform(get("/api/v1/sos/active"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(1002));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"COUNSELOR", "ADMIN", "CONTACT"})
    void nonStudentCannotTriggerSos(UserRole role) throws Exception {
        mockMvc.perform(post("/api/v1/sos/trigger")
                        .with(as(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_TRIGGER_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"COUNSELOR", "ADMIN", "CONTACT"})
    void nonStudentCannotGetActiveSos(UserRole role) throws Exception {
        mockMvc.perform(get("/api/v1/sos/active")
                        .with(as(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));
    }

    @Test
    void blankIdempotencyKeyReturnsBadRequest() throws Exception {
        String invalidBody = """
                {
                    \"idempotencyKey\": \"   \",
                    \"latitude\": 10.8700,
                    \"longitude\": 106.8030
                }
                """;

        mockMvc.perform(post("/api/v1/sos/trigger")
                        .with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1004));
    }

    @Test
    void invalidLatitudeReturnsBadRequest() throws Exception {
        String invalidBody = """
                {
                    \"idempotencyKey\": \"key-123\",
                    \"latitude\": 999.0,
                    \"longitude\": 106.8030
                }
                """;

        mockMvc.perform(post("/api/v1/sos/trigger")
                        .with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1004));
    }
}
