package com.se100.se100backend.controller;

import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.RegisterResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.AuthService;
import com.se100.se100backend.service.StudentConsentService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Đăng ký là public; chấp thuận dữ liệu chỉ dành cho STUDENT (chạy SecurityConfig thật).
 */
@WebMvcTest({AuthController.class, StudentConsentController.class})
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class StudentRegistrationSecurityTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private AuthService authService;
    @MockitoBean private StudentConsentService consentService;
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
    void registerIsPublic() throws Exception {
        when(authService.register(any())).thenReturn(RegisterResponse.builder().email("a@gm.uit.edu.vn").build());

        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentCode\":\"23520101\",\"email\":\"23520101@gm.uit.edu.vn\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("a@gm.uit.edu.vn"));
    }

    @Test
    void verifyIsPublicButEnforcesPasswordPolicyAndOtpFormat() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register/verify").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@gm.uit.edu.vn\",\"otp\":\"12ab\",\"password\":\"123456\",\"confirmPassword\":\"123456\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.otp").exists())
                .andExpect(jsonPath("$.data.password").exists())
                .andExpect(jsonPath("$.data.consentScopes").exists());
    }

    @Test
    void studentCanGrantConsents() throws Exception {
        when(consentService.grant(any(), any(), any())).thenReturn(List.of());

        mockMvc.perform(post("/api/v1/students/me/consents").with(as(UserRole.STUDENT)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scopes\":[\"DATA_PURPOSE\",\"WORKING_HOURS\",\"PROFILE_VIEWERS\",\"ALERT_CONDITIONS\"]}"))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"COUNSELOR", "ADMIN", "CONTACT"})
    void onlyStudentsCanGrantConsents(UserRole role) throws Exception {
        mockMvc.perform(post("/api/v1/students/me/consents").with(as(role)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scopes\":[\"DATA_PURPOSE\"]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void consentRejectsUnknownScopeAndEmptyList() throws Exception {
        mockMvc.perform(post("/api/v1/students/me/consents").with(as(UserRole.STUDENT)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scopes\":[\"SELL_DATA\"]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/students/me/consents").with(as(UserRole.STUDENT)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scopes\":[]}"))
                .andExpect(status().isBadRequest());
    }
}
