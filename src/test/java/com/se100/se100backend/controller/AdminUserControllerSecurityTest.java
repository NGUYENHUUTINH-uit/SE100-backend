package com.se100.se100backend.controller;

import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.AdminUserService;
import com.se100.se100backend.service.SystemLogService;
import com.se100.se100backend.dto.admin.PageResponse;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Chạy SecurityConfig thật để chứng minh chỉ ADMIN gọi được /api/v1/admin/**.
 */
@WebMvcTest(AdminUserController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
class AdminUserControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminUserService adminUserService;
    @MockitoBean
    private SystemLogService systemLogService;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;
    @MockitoBean
    private JpaMetamodelMappingContext jpaMetamodelMappingContext; // @EnableJpaAuditing trên class main

    private static RequestPostProcessor as(UserRole role) {
        User user = User.builder().userId(7).username("u7").role(role).status(UserStatus.ACTIVE).build();
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void anonymousGets401() throws Exception {
        mockMvc.perform(get("/api/v1/admin/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(1002));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT", "COUNSELOR", "CONTACT"})
    void nonAdminGets403AndIsLogged(UserRole role) throws Exception {
        mockMvc.perform(get("/api/v1/admin/users").with(as(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));

        // ck_log_target: TargetEntity/TargetEntityID cùng NULL, đường dẫn nằm trong Note
        verify(systemLogService).log(any(User.class), eq("ACCESS_DENIED"), isNull(),
                isNull(), eq(LogResult.DENIED), eq("GET /api/v1/admin/users"));
    }

    @Test
    void adminCanSearchWithRoleAndStatusFilters() throws Exception {
        when(adminUserService.search(any(), any())).thenReturn(PageResponse.<com.se100.se100backend.dto.admin.UserSummaryResponse>builder()
                .content(List.of()).page(0).size(20).totalElements(0).totalPages(0).build());

        mockMvc.perform(get("/api/v1/admin/users").param("role", "COUNSELOR").param("status", "LOCKED").with(as(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));

        verify(adminUserService).search(
                argThat(filter -> filter.role() == UserRole.COUNSELOR && filter.status() == UserStatus.LOCKED && !filter.includeDeleted()),
                argThat(pageable -> pageable.getPageSize() == 20 && pageable.getSort().getOrderFor("createdAt") != null));
    }

    @Test
    void invalidEnumQueryParamGets400() throws Exception {
        mockMvc.perform(get("/api/v1/admin/users").param("role", "SUPERUSER").with(as(UserRole.ADMIN)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1004));
    }

    @Test
    void statusChangeRequiresReason() throws Exception {
        mockMvc.perform(patch("/api/v1/admin/users/5/status").with(as(UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"LOCKED\",\"reason\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.reason").exists());
    }

    @Test
    void invalidEnumInBodyGets400() throws Exception {
        mockMvc.perform(patch("/api/v1/admin/users/5/status").with(as(UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELETED\",\"reason\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1004));
    }
}
