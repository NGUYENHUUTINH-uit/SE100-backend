package com.se100.se100backend.controller;

import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.availability.ScheduleConfigResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.CounselorAvailabilityService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CounselorAvailabilityController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class CounselorAvailabilitySecurityTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private CounselorAvailabilityService availabilityService;
    @MockitoBean private SystemLogService systemLogService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private static final String BODY = "{\"startTime\":\"2030-01-07T08:00:00\",\"endTime\":\"2030-01-07T11:30:00\",\"location\":\"Phòng A1.204\"}";

    private static RequestPostProcessor as(UserRole role) {
        User user = User.builder().userId(7).username("u7").role(role).status(UserStatus.ACTIVE).build();
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void counselorCanCreateSlots() throws Exception {
        when(availabilityService.createSlots(any(), any())).thenReturn(List.of());

        mockMvc.perform(post("/api/v1/counselor/availability").with(as(UserRole.COUNSELOR))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT", "ADMIN", "CONTACT"})
    void onlyCounselorsCanManageAvailability(UserRole role) throws Exception {
        mockMvc.perform(post("/api/v1/counselor/availability").with(as(role))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void missingTimesAreRejected() throws Exception {
        mockMvc.perform(post("/api/v1/counselor/availability").with(as(UserRole.COUNSELOR))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"location\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.startTime").exists());
    }

    @Test
    void listAcceptsIsoDateTimeRange() throws Exception {
        when(availabilityService.listSlots(any(), any(), any())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/counselor/availability").with(as(UserRole.COUNSELOR))
                        .param("from", "2030-01-06T00:00:00").param("to", "2030-01-13T00:00:00"))
                .andExpect(status().isOk());
    }

    @Test
    void configAllowsCounselorAndForbidsStudent() throws Exception {
        when(availabilityService.getScheduleConfig()).thenReturn(ScheduleConfigResponse.builder()
                .sessionDurationMinutes(50).serviceHours(List.of()).build());

        mockMvc.perform(get("/api/v1/counselor/availability/config").with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sessionDurationMinutes").value(50));

        mockMvc.perform(get("/api/v1/counselor/availability/config").with(as(UserRole.STUDENT)))
                .andExpect(status().isForbidden());
    }
}
