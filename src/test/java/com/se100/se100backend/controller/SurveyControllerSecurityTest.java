package com.se100.se100backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.se100.se100backend.config.CorsConfig;
import com.se100.se100backend.dto.survey.CreateSurveyRequest;
import com.se100.se100backend.dto.survey.ScoreThresholdDto;
import com.se100.se100backend.dto.survey.ScoringRulesDto;
import com.se100.se100backend.dto.survey.SurveyOptionDto;
import com.se100.se100backend.dto.survey.SurveyQuestionDto;
import com.se100.se100backend.dto.survey.SurveyResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.SurveyService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SurveyController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.cors.allowed-origin-patterns=http://localhost:[*]")
class SurveyControllerSecurityTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean private SurveyService surveyService;
    @MockitoBean private SystemLogService systemLogService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private org.springframework.data.jpa.mapping.JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private RequestPostProcessor as(UserRole role) {
        User user = User.builder()
                .userId(role == UserRole.ADMIN ? 1 : (role == UserRole.COUNSELOR ? 2 : 3))
                .username("user_" + role.name().toLowerCase())
                .role(role)
                .status(UserStatus.ACTIVE)
                .build();
        return authentication(new UsernamePasswordAuthenticationToken(
                user,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))
        ));
    }

    private CreateSurveyRequest sampleRequest() {
        return CreateSurveyRequest.builder()
                .title("Khảo sát sức khỏe tâm lý")
                .source("DASS-21")
                .version("v1.0")
                .questions(List.of(
                        SurveyQuestionDto.builder()
                                .id("q1")
                                .order(1)
                                .content("Bạn có cảm thấy lo lắng không?")
                                .isRequired(true)
                                .options(List.of(
                                        SurveyOptionDto.builder().id("opt1").text("Không bao giờ").score(0).build(),
                                        SurveyOptionDto.builder().id("opt2").text("Thường xuyên").score(3).build()
                                ))
                                .build()
                ))
                .scoringRules(ScoringRulesDto.builder()
                        .maxScore(3)
                        .thresholds(List.of(
                                ScoreThresholdDto.builder().minScore(0).maxScore(1).level("Bình thường").description("Ổn").build(),
                                ScoreThresholdDto.builder().minScore(2).maxScore(3).level("Căng thẳng").description("Cần hỗ trợ").build()
                        ))
                        .build())
                .build();
    }

    @Test
    void unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/surveys"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createSurvey_asAdmin_allowed() throws Exception {
        when(surveyService.createSurvey(any(), any())).thenReturn(SurveyResponse.builder().surveyId(1).title("Khảo sát").build());

        mockMvc.perform(post("/api/v1/surveys")
                        .with(as(UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleRequest())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201));
    }

    @Test
    void createSurvey_asCounselor_allowed() throws Exception {
        when(surveyService.createSurvey(any(), any())).thenReturn(SurveyResponse.builder().surveyId(1).title("Khảo sát").build());

        mockMvc.perform(post("/api/v1/surveys")
                        .with(as(UserRole.COUNSELOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleRequest())))
                .andExpect(status().isCreated());
    }

    @Test
    void createSurvey_asStudent_forbidden() throws Exception {
        mockMvc.perform(post("/api/v1/surveys")
                        .with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleRequest())))
                .andExpect(status().isForbidden());
    }

    @Test
    void approveSurvey_asCounselor_allowed() throws Exception {
        when(surveyService.approveSurvey(any(), eq(1))).thenReturn(SurveyResponse.builder().surveyId(1).isApproved(true).build());

        mockMvc.perform(put("/api/v1/surveys/1/approve")
                        .with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isApproved").value(true));
    }

    @Test
    void approveSurvey_asAdmin_forbidden() throws Exception {
        // Quyết định số 4: Admin không được phép duyệt bộ khảo sát
        mockMvc.perform(put("/api/v1/surveys/1/approve")
                        .with(as(UserRole.ADMIN)))
                .andExpect(status().isForbidden());
    }

    @Test
    void approveSurvey_asStudent_forbidden() throws Exception {
        mockMvc.perform(put("/api/v1/surveys/1/approve")
                        .with(as(UserRole.STUDENT)))
                .andExpect(status().isForbidden());
    }

    @Test
    void activateAndDeactivateSurvey_optionARbac() throws Exception {
        when(surveyService.activateSurvey(any(), eq(1))).thenReturn(SurveyResponse.builder().surveyId(1).isActiveVersion(true).build());
        when(surveyService.deactivateSurvey(any(), eq(1))).thenReturn(SurveyResponse.builder().surveyId(1).isActiveVersion(false).build());

        mockMvc.perform(put("/api/v1/surveys/1/activate").with(as(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isActiveVersion").value(true));
        mockMvc.perform(put("/api/v1/surveys/1/activate").with(as(UserRole.COUNSELOR)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/surveys/1/deactivate").with(as(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isActiveVersion").value(false));
        mockMvc.perform(put("/api/v1/surveys/1/deactivate").with(as(UserRole.COUNSELOR)))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateAndDeleteSurvey_staffAllowed_studentForbidden() throws Exception {
        when(surveyService.updateSurvey(any(), eq(1), any())).thenReturn(SurveyResponse.builder().surveyId(1).title("Updated").build());

        mockMvc.perform(put("/api/v1/surveys/1")
                        .with(as(UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleRequest())))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/surveys/1")
                        .with(as(UserRole.COUNSELOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleRequest())))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/surveys/1")
                        .with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleRequest())))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/surveys/1").with(as(UserRole.ADMIN)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/surveys/1").with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/surveys/1").with(as(UserRole.STUDENT)))
                .andExpect(status().isForbidden());
    }

    @Test
    void listActiveSurveys_asStudent_allowed() throws Exception {
        when(surveyService.listActiveSurveysForStudent()).thenReturn(List.of(
                SurveyResponse.builder().surveyId(1).title("Khảo sát hoạt động").isApproved(true).isActiveVersion(true).build()
        ));

        mockMvc.perform(get("/api/v1/surveys/active")
                        .with(as(UserRole.STUDENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].surveyId").value(1));
    }

    @Test
    void submitSurvey_asStudent_allowed() throws Exception {
        com.se100.se100backend.dto.survey.SubmitSurveyRequest submitReq = com.se100.se100backend.dto.survey.SubmitSurveyRequest.builder()
                .surveyId(1)
                .answers(List.of(com.se100.se100backend.dto.survey.SurveyAnswerItemDto.builder()
                        .questionId("q1").optionId("opt1").score(1).build()))
                .build();

        when(surveyService.submitSurvey(any(), any())).thenReturn(com.se100.se100backend.dto.survey.SurveyResultResponse.builder()
                .resultId(10)
                .score(1.0)
                .build());

        mockMvc.perform(post("/api/v1/surveys/submit")
                        .with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(submitReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.resultId").value(10));
    }

    @Test
    void submitSurvey_asAdmin_forbidden() throws Exception {
        com.se100.se100backend.dto.survey.SubmitSurveyRequest submitReq = com.se100.se100backend.dto.survey.SubmitSurveyRequest.builder()
                .surveyId(1)
                .answers(List.of(com.se100.se100backend.dto.survey.SurveyAnswerItemDto.builder()
                        .questionId("q1").optionId("opt1").score(1).build()))
                .build();

        mockMvc.perform(post("/api/v1/surveys/submit")
                        .with(as(UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(submitReq)))
                .andExpect(status().isForbidden());
    }

    @Test
    void getMyLatestResult_asStudent_allowed() throws Exception {
        when(surveyService.getMyLatestResult(any())).thenReturn(com.se100.se100backend.dto.survey.SurveyResultResponse.builder()
                .resultId(10)
                .score(2.0)
                .build());

        mockMvc.perform(get("/api/v1/surveys/results/my-latest")
                        .with(as(UserRole.STUDENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.resultId").value(10));
    }

    @Test
    void getStudentResults_asCounselor_allowed() throws Exception {
        when(surveyService.getStudentResultsForCounselor(any(), eq(3))).thenReturn(List.of(
                com.se100.se100backend.dto.survey.SurveyResultResponse.builder().resultId(10).studentId(3).build()
        ));

        mockMvc.perform(get("/api/v1/surveys/results/students/3")
                        .with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].resultId").value(10));
    }

    @Test
    void getStudentResults_asStudent_forbidden() throws Exception {
        mockMvc.perform(get("/api/v1/surveys/results/students/3")
                        .with(as(UserRole.STUDENT)))
                .andExpect(status().isForbidden());
    }

    @Test
    void listAllResults_asCounselor_allowed() throws Exception {
        when(surveyService.listAllResultsForStaff(any(), eq(1), eq(com.se100.se100backend.enums.SurveyResultStatus.COMPLETE), eq("2152")))
                .thenReturn(List.of(
                        com.se100.se100backend.dto.survey.SurveyResultResponse.builder().resultId(21).studentCode("21522648").build()
                ));

        mockMvc.perform(get("/api/v1/surveys/results")
                        .param("surveyId", "1")
                        .param("status", "COMPLETE")
                        .param("keyword", "2152")
                        .with(as(UserRole.COUNSELOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].resultId").value(21));
    }

    @Test
    void adminCannotReadStudentSurveyResults() throws Exception {
        mockMvc.perform(get("/api/v1/surveys/results").with(as(UserRole.ADMIN)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/surveys/results/students/5").with(as(UserRole.ADMIN)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/surveys/results/21").with(as(UserRole.ADMIN)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(surveyService);
    }

    @Test
    void listAllResults_asStudent_forbidden() throws Exception {
        mockMvc.perform(get("/api/v1/surveys/results")
                        .with(as(UserRole.STUDENT)))
                .andExpect(status().isForbidden());
    }
}
