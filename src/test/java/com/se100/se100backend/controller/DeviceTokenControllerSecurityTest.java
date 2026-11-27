package com.se100.se100backend.controller;

import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.DevicePlatform;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.DeviceTokenService;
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

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DeviceTokenController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
class DeviceTokenControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DeviceTokenService deviceTokenService;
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
    void unauthenticated_putToken_returns401() throws Exception {
        mockMvc.perform(put("/api/v1/devices/token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fcmToken": "sample-token", "platform": "ANDROID"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT", "CONTACT"})
    void studentAndContact_putToken_returns200(UserRole role) throws Exception {
        mockMvc.perform(put("/api/v1/devices/token")
                        .with(asRole(role, 10))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fcmToken": "fcm-token-123", "platform": "ANDROID"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(deviceTokenService).register(org.mockito.ArgumentMatchers.any(User.class), eq("fcm-token-123"), eq(DevicePlatform.ANDROID));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT", "CONTACT"})
    void studentAndContact_unregisterToken_returns200(UserRole role) throws Exception {
        mockMvc.perform(post("/api/v1/devices/token/unregister")
                        .with(asRole(role, 10))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fcmToken": "fcm-token-123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(deviceTokenService).unregister(10, "fcm-token-123");
    }

    @Test
    void blankToken_returns400() throws Exception {
        mockMvc.perform(put("/api/v1/devices/token")
                        .with(asRole(UserRole.STUDENT, 10))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fcmToken": "", "platform": "ANDROID"}
                                """))
                .andExpect(status().isBadRequest());
    }
}
