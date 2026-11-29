package com.se100.se100backend.controller;

import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.appointment.CounselorAppointmentResponse;
import com.se100.se100backend.dto.session.CounselingSessionDetailResponse;
import com.se100.se100backend.dto.session.SessionNoteVersionResponse;
import com.se100.se100backend.dto.session.SessionWorkspaceResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.JwtAccessDeniedHandler;
import com.se100.se100backend.security.JwtAuthenticationEntryPoint;
import com.se100.se100backend.security.JwtAuthenticationFilter;
import com.se100.se100backend.security.JwtTokenProvider;
import com.se100.se100backend.security.SecurityConfig;
import com.se100.se100backend.service.CounselingSessionService;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CounselingSessionController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class CounselingSessionSecurityTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private CounselingSessionService counselingSessionService;
    @MockitoBean private SystemLogService systemLogService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private static RequestPostProcessor as(UserRole role) {
        User user = User.builder().userId(7).username("c7").role(role).status(UserStatus.ACTIVE).build();
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void counselorCanGetAndSaveSessionWorkspace() throws Exception {
        SessionWorkspaceResponse ws = SessionWorkspaceResponse.builder()
                .appointment(CounselorAppointmentResponse.builder().appointmentId(100).status(AppointmentStatus.COMPLETED).build())
                .session(CounselingSessionDetailResponse.builder()
                        .sessionId(201)
                        .latest(SessionNoteVersionResponse.builder().versionId(501).version(1).content("Nội dung").build())
                        .versions(List.of())
                        .build())
                .canEdit(true)
                .build();

        when(counselingSessionService.getWorkspace(any(), eq(100))).thenReturn(ws);
        mockMvc.perform(get("/api/v1/counselor/appointments/100/session").with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.canEdit").value(true))
                .andExpect(jsonPath("$.data.session.sessionId").value(201));

        when(counselingSessionService.saveSession(any(), eq(100), any())).thenReturn(ws);
        mockMvc.perform(post("/api/v1/counselor/appointments/100/session").with(as(UserRole.COUNSELOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Trao đổi trực tiếp\",\"sharedInstructions\":\"Hít thở sâu\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.session.latest.version").value(1));
    }

    @Test
    void saveSessionRequiresContent() throws Exception {
        mockMvc.perform(post("/api/v1/counselor/appointments/100/session").with(as(UserRole.COUNSELOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"   \",\"sharedInstructions\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.content").exists());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT", "ADMIN", "CONTACT"})
    void nonCounselorsCannotAccessSessionNotes(UserRole role) throws Exception {
        mockMvc.perform(get("/api/v1/counselor/appointments/100/session").with(as(role)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/counselor/appointments/100/session").with(as(role))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"x\"}"))
                .andExpect(status().isForbidden());
    }
}
