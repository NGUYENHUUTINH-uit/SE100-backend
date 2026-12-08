package com.se100.se100backend.controller;

import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.ForgotPasswordResponse;
import com.se100.se100backend.dto.VerifyPasswordResetOtpResponse;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.JwtAccessDeniedHandler;
import com.se100.se100backend.security.JwtAuthenticationEntryPoint;
import com.se100.se100backend.security.JwtAuthenticationFilter;
import com.se100.se100backend.security.JwtTokenProvider;
import com.se100.se100backend.security.SecurityConfig;
import com.se100.se100backend.service.AuthService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Các endpoint Quên mật khẩu phải public và kiểm tra đầy đủ @Valid (chạy SecurityConfig thật).
 */
@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class PasswordResetSecurityTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private AuthService authService;
    @MockitoBean private SystemLogService systemLogService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    @Test
    void forgotPasswordIsPublic() throws Exception {
        when(authService.requestPasswordReset(any())).thenReturn(
                ForgotPasswordResponse.builder().email("21520001@gm.uit.edu.vn").ttlSeconds(300).build());

        mockMvc.perform(post("/api/v1/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentCode\":\"21520001\",\"email\":\"21520001@gm.uit.edu.vn\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("21520001@gm.uit.edu.vn"))
                .andExpect(jsonPath("$.data.ttlSeconds").value(300));
    }

    @Test
    void verifyOtpIsPublicAndValidatesSixDigits() throws Exception {
        when(authService.verifyPasswordResetOtp(any())).thenReturn(
                VerifyPasswordResetOtpResponse.builder().email("21520001@gm.uit.edu.vn").resetToken("tok123").build());

        mockMvc.perform(post("/api/v1/auth/forgot-password/verify").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"21520001@gm.uit.edu.vn\",\"otp\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.resetToken").value("tok123"));

        mockMvc.perform(post("/api/v1/auth/forgot-password/verify").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bad-email\",\"otp\":\"12ab\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.email").exists())
                .andExpect(jsonPath("$.data.otp").exists());
    }

    @Test
    void resetPasswordIsPublicAndEnforcesPasswordPolicy() throws Exception {
        doNothing().when(authService).resetPassword(any());

        mockMvc.perform(post("/api/v1/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"21520001@gm.uit.edu.vn","resetToken":"tok123",
                                "newPassword":"NewStrong1","confirmNewPassword":"NewStrong1","logoutAllDevices":true}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"21520001@gm.uit.edu.vn","resetToken":"",
                                "newPassword":"weak","confirmNewPassword":"weak"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.resetToken").exists())
                .andExpect(jsonPath("$.data.newPassword").exists());
    }
}
