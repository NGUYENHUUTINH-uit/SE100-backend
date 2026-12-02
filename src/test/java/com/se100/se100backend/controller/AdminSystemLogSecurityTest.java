package com.se100.se100backend.controller;

import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.admin.PageResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.AdminSystemLogService;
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

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminSystemLogController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class AdminSystemLogSecurityTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private AdminSystemLogService adminSystemLogService;
    @MockitoBean private SystemLogService systemLogService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private static RequestPostProcessor as(UserRole role) {
        User user = User.builder().userId(1).username("u1").role(role).status(UserStatus.ACTIVE).build();
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void adminCanSearchWithFilters() throws Exception {
        when(adminSystemLogService.search(any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(PageResponse.<com.se100.se100backend.dto.admin.SystemLogResponse>builder().content(List.of()).build());

        mockMvc.perform(get("/api/v1/admin/system-logs").with(as(UserRole.ADMIN))
                        .param("username", "cv").param("action", "LOGIN").param("result", "DENIED")
                        .param("from", "2026-12-01").param("to", "2026-12-02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isArray());
        verify(adminSystemLogService).search("cv", "LOGIN", LogResult.DENIED,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 2), 0, 50);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT", "COUNSELOR", "CONTACT"})
    void nonAdminForbidden(UserRole role) throws Exception {
        mockMvc.perform(get("/api/v1/admin/system-logs").with(as(role))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/system-logs/actions").with(as(role))).andExpect(status().isForbidden());
    }

    @Test
    void anonymousUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/admin/system-logs")).andExpect(status().isUnauthorized());
    }
}
