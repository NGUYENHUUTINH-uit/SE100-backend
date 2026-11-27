package com.se100.se100backend.controller;

import com.se100.se100backend.dto.contact.ContactAlertDetailResponse;
import com.se100.se100backend.dto.contact.ContactAlertsListResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ContactAlertResponseAction;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.ContactAlertService;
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

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ContactAlertController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
class ContactAlertControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ContactAlertService contactAlertService;
    @MockitoBean
    private SystemLogService systemLogService;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;
    @MockitoBean
    private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private static RequestPostProcessor asRole(UserRole role, int userId) {
        User user = User.builder()
                .userId(userId)
                .username("user" + userId)
                .passwordHash("hash")
                .role(role)
                .status(UserStatus.ACTIVE)
                .build();
        return authentication(new UsernamePasswordAuthenticationToken(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/contacts/alerts"))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT", "COUNSELOR", "ADMIN"})
    void nonContactRole_returns403(UserRole role) throws Exception {
        mockMvc.perform(get("/api/v1/contacts/alerts").with(asRole(role, 5)))
                .andExpect(status().isForbidden());
    }

    @Test
    void contactRole_getAlerts_returns200() throws Exception {
        when(contactAlertService.getAlerts(any(User.class), eq(0), eq(20)))
                .thenReturn(ContactAlertsListResponse.builder()
                        .linkedStudents(List.of())
                        .activeAlerts(List.of())
                        .pastAlerts(List.of())
                        .page(0).size(20).totalElements(0)
                        .build());

        mockMvc.perform(get("/api/v1/contacts/alerts").with(asRole(UserRole.CONTACT, 21)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    void contactRole_otherContactAlert_returns403() throws Exception {
        when(contactAlertService.getAlertDetail(any(User.class), eq(999)))
                .thenThrow(new AppException(ErrorCode.UNAUTHORIZED));

        mockMvc.perform(get("/api/v1/contacts/alerts/999").with(asRole(UserRole.CONTACT, 22)))
                .andExpect(status().isForbidden());
    }

    @Test
    void contactRole_respondClosedAlert_returns400() throws Exception {
        when(contactAlertService.respond(any(User.class), eq(101), eq(ContactAlertResponseAction.CAN_HELP)))
                .thenThrow(new AppException(ErrorCode.EVENT_ALREADY_CLOSED));

        mockMvc.perform(post("/api/v1/contacts/alerts/101/respond")
                        .with(asRole(UserRole.CONTACT, 21))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"action": "CAN_HELP"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void contactRole_respondValid_returns200() throws Exception {
        when(contactAlertService.respond(any(User.class), eq(101), eq(ContactAlertResponseAction.CAN_HELP)))
                .thenReturn(ContactAlertDetailResponse.builder()
                        .alertId(101)
                        .requestCode("SOS-123")
                        .canHelp(true)
                        .statusText("Có thể hỗ trợ")
                        .build());

        mockMvc.perform(post("/api/v1/contacts/alerts/101/respond")
                        .with(asRole(UserRole.CONTACT, 21))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"action": "CAN_HELP"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.canHelp").value(true));
    }
}
