package com.se100.se100backend.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.se100.se100backend.dto.survey.*;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.Survey;
import com.se100.se100backend.entity.SurveyResult;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.SurveyRepository;
import com.se100.se100backend.repository.SurveyResultRepository;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SurveyServiceImplTest {

    @Mock
    private SurveyRepository surveyRepository;

    @Mock
    private SurveyResultRepository surveyResultRepository;

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private CounselorRepository counselorRepository;

    @Mock
    private com.se100.se100backend.repository.SupportProfileRepository supportProfileRepository;

    @Mock
    private SystemLogService systemLogService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private SurveyServiceImpl surveyService;

    private User adminUser;
    private User counselorUser;
    private Counselor counselorEntity;
    private User studentUser;
    private com.se100.se100backend.entity.Student studentEntity;

    @BeforeEach
    void setUp() {
        surveyService = new SurveyServiceImpl(surveyRepository, surveyResultRepository, studentRepository, counselorRepository, supportProfileRepository, systemLogService, objectMapper);

        adminUser = User.builder().userId(1).username("admin").role(UserRole.ADMIN).status(UserStatus.ACTIVE).build();
        counselorUser = User.builder().userId(2).username("counselor").role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
        counselorEntity = Counselor.builder().counselorId(2).user(counselorUser).fullName("ThS. Nguyễn Văn Tâm").build();
        studentUser = User.builder().userId(3).username("student").role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();
        studentEntity = com.se100.se100backend.entity.Student.builder()
                .studentId(3)
                .studentCode("21520003")
                .fullName("Lê Văn C")
                .user(studentUser)
                .build();
    }

    private CreateSurveyRequest sampleRequest() {
        return CreateSurveyRequest.builder()
                .title("Khảo sát căng thẳng học đường")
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
    void createSurvey_asAdmin_success_createsDraft() {
        CreateSurveyRequest request = sampleRequest();
        when(surveyRepository.findByTitleAndVersionAndDeletedAtIsNull("Khảo sát căng thẳng học đường", "v1.0"))
                .thenReturn(Optional.empty());
        when(surveyRepository.save(any(Survey.class))).thenAnswer(invocation -> {
            Survey s = invocation.getArgument(0);
            s.setSurveyId(10);
            s.setCreatedAt(LocalDateTime.now());
            return s;
        });

        SurveyResponse response = surveyService.createSurvey(adminUser, request);

        assertThat(response).isNotNull();
        assertThat(response.getSurveyId()).isEqualTo(10);
        assertThat(response.getTitle()).isEqualTo("Khảo sát căng thẳng học đường");
        assertThat(response.getIsApproved()).isFalse();
        assertThat(response.getIsActiveVersion()).isFalse();
        assertThat(response.getQuestions()).hasSize(1);
        verify(systemLogService).log(eq(adminUser), eq("SURVEY_CREATE"), eq("Surveys"), eq(10), eq(LogResult.SUCCESS), anyString());
    }

    @Test
    void createSurvey_asStudent_throwsStaffOnly() {
        assertThatThrownBy(() -> surveyService.createSurvey(studentUser, sampleRequest()))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.STAFF_ONLY);
    }

    @Test
    void createSurvey_duplicateTitleAndVersion_throwsAlreadyExists() {
        CreateSurveyRequest request = sampleRequest();
        when(surveyRepository.findByTitleAndVersionAndDeletedAtIsNull("Khảo sát căng thẳng học đường", "v1.0"))
                .thenReturn(Optional.of(Survey.builder().surveyId(9).build()));

        assertThatThrownBy(() -> surveyService.createSurvey(counselorUser, request))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SURVEY_ALREADY_EXISTS);
    }

    @Test
    void approveSurvey_asCounselor_success_setsApproved() {
        Survey draft = Survey.builder()
                .surveyId(10)
                .title("Khảo sát căng thẳng học đường")
                .version("v1.0")
                .isApproved(false)
                .createdBy(adminUser)
                .questions(json(sampleRequest().getQuestions()))
                .scoringRules(json(sampleRequest().getScoringRules()))
                .build();

        when(counselorRepository.findById(2)).thenReturn(Optional.of(counselorEntity));
        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(draft));
        when(surveyRepository.save(any(Survey.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SurveyResponse response = surveyService.approveSurvey(counselorUser, 10);

        assertThat(response.getIsApproved()).isTrue();
        assertThat(response.getApprovedById()).isEqualTo(2);
        assertThat(response.getApprovedByName()).isEqualTo("ThS. Nguyễn Văn Tâm");
        verify(systemLogService).log(eq(counselorUser), eq("SURVEY_APPROVE"), eq("Surveys"), eq(10), eq(LogResult.SUCCESS), anyString());
    }

    @Test
    void approveSurvey_asAdmin_throwsCounselorOnlyApprove_Decision4() {
        // Quyết định thiết kế số 4: Admin KHÔNG được duyệt bộ khảo sát, chỉ Chuyên viên tâm lý mới có thẩm quyền
        assertThatThrownBy(() -> surveyService.approveSurvey(adminUser, 10))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.COUNSELOR_ONLY_APPROVE);

        verify(systemLogService).log(eq(adminUser), eq("SURVEY_APPROVE"), eq("Surveys"), eq(10), eq(LogResult.DENIED), anyString());
    }

    @Test
    void approveSurvey_alreadyApproved_throwsAlreadyApproved() {
        Survey alreadyApproved = Survey.builder()
                .surveyId(10)
                .isApproved(true)
                .build();

        when(counselorRepository.findById(2)).thenReturn(Optional.of(counselorEntity));
        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(alreadyApproved));

        assertThatThrownBy(() -> surveyService.approveSurvey(counselorUser, 10))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SURVEY_ALREADY_APPROVED);
    }

    @Test
    void activateSurvey_whenApproved_success() {
        Survey approved = Survey.builder()
                .surveyId(10)
                .title("Khảo sát căng thẳng học đường")
                .isApproved(true)
                .isActiveVersion(false)
                .questions(json(sampleRequest().getQuestions()))
                .scoringRules(json(sampleRequest().getScoringRules()))
                .build();

        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(approved));
        when(surveyRepository.save(any(Survey.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SurveyResponse response = surveyService.activateSurvey(adminUser, 10);

        assertThat(response.getIsActiveVersion()).isTrue();
        verify(surveyRepository).deactivateAllOtherActiveSurveys(10);
        verify(systemLogService).log(eq(adminUser), eq("SURVEY_ACTIVATE"), eq("Surveys"), eq(10), eq(LogResult.SUCCESS), anyString());
    }

    @Test
    void activateSurvey_asCounselor_throwsAdminOnlyActivate_OptionA() {
        assertThatThrownBy(() -> surveyService.activateSurvey(counselorUser, 10))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.ADMIN_ONLY_ACTIVATE);
        verify(systemLogService).log(eq(counselorUser), eq("SURVEY_ACTIVATE"), eq("Surveys"), eq(10), eq(LogResult.DENIED), anyString());
    }

    @Test
    void deactivateSurvey_asAdmin_success_andCounselorForbidden() {
        Survey active = Survey.builder().surveyId(10).title("T").version("v1.0").isApproved(true).isActiveVersion(true).build();
        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(active));
        when(surveyRepository.save(any(Survey.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SurveyResponse res = surveyService.deactivateSurvey(adminUser, 10);
        assertThat(res.getIsActiveVersion()).isFalse();
        verify(systemLogService).log(eq(adminUser), eq("SURVEY_DEACTIVATE"), eq("Surveys"), eq(10), eq(LogResult.SUCCESS), anyString());

        assertThatThrownBy(() -> surveyService.deactivateSurvey(counselorUser, 10))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.ADMIN_ONLY_ACTIVATE);
    }

    @Test
    void updateSurvey_draftSuccess_andApprovedForbidden_andDuplicateForbidden() {
        Survey draft = Survey.builder().surveyId(10).title("Cũ").version("v1.0").isApproved(false).build();
        CreateSurveyRequest req = sampleRequest();
        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(draft));
        when(surveyRepository.findByTitleAndVersionAndDeletedAtIsNullAndSurveyIdNot("Khảo sát căng thẳng học đường", "v1.0", 10))
                .thenReturn(Optional.empty());
        when(surveyRepository.save(any(Survey.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SurveyResponse updated = surveyService.updateSurvey(adminUser, 10, req);
        assertThat(updated.getTitle()).isEqualTo("Khảo sát căng thẳng học đường");
        assertThat(updated.getUpdatedAt()).isNotNull();
        verify(systemLogService).log(eq(adminUser), eq("SURVEY_UPDATE"), eq("Surveys"), eq(10), eq(LogResult.SUCCESS), anyString());

        Survey approved = Survey.builder().surveyId(11).isApproved(true).build();
        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(11)).thenReturn(Optional.of(approved));
        assertThatThrownBy(() -> surveyService.updateSurvey(counselorUser, 11, req))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SURVEY_EDIT_APPROVED_FORBIDDEN);

        when(surveyRepository.findByTitleAndVersionAndDeletedAtIsNullAndSurveyIdNot("Khảo sát căng thẳng học đường", "v1.0", 10))
                .thenReturn(Optional.of(Survey.builder().surveyId(99).build()));
        assertThatThrownBy(() -> surveyService.updateSurvey(counselorUser, 10, req))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SURVEY_ALREADY_EXISTS);
    }

    @Test
    void deleteSurvey_inactiveSuccess_andActiveForbidden() {
        Survey inactive = Survey.builder().surveyId(10).title("T").version("v1.0").isActiveVersion(false).build();
        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(inactive));
        when(surveyRepository.save(any(Survey.class))).thenAnswer(invocation -> invocation.getArgument(0));

        surveyService.deleteSurvey(counselorUser, 10);
        assertThat(inactive.getDeletedAt()).isNotNull();
        verify(systemLogService).log(eq(counselorUser), eq("SURVEY_DELETE"), eq("Surveys"), eq(10), eq(LogResult.SUCCESS), anyString());

        Survey active = Survey.builder().surveyId(12).isActiveVersion(true).build();
        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(12)).thenReturn(Optional.of(active));
        assertThatThrownBy(() -> surveyService.deleteSurvey(adminUser, 12))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SURVEY_DELETE_ACTIVE_FORBIDDEN);
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String overlappingRulesJson() {
        return json(ScoringRulesDto.builder()
                .maxScore(3)
                .thresholds(List.of(
                        ScoreThresholdDto.builder().minScore(0).maxScore(2).level("Bình thường").description("Ổn").build(),
                        ScoreThresholdDto.builder().minScore(2).maxScore(3).level("Căng thẳng").description("Cần hỗ trợ").build()
                ))
                .build());
    }

    @Test
    void approveSurvey_storedOverlappingThresholds_throwsInvalidScoring() {
        Survey legacy = Survey.builder()
                .surveyId(10)
                .isApproved(false)
                .questions(json(sampleRequest().getQuestions()))
                .scoringRules(overlappingRulesJson())
                .build();

        when(counselorRepository.findById(2)).thenReturn(Optional.of(counselorEntity));
        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(legacy));

        assertThatThrownBy(() -> surveyService.approveSurvey(counselorUser, 10))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SURVEY_INVALID_SCORING);
        verify(surveyRepository, org.mockito.Mockito.never()).save(any(Survey.class));
    }

    @Test
    void activateSurvey_storedOverlappingThresholds_throwsInvalidScoring() {
        Survey legacy = Survey.builder()
                .surveyId(8)
                .title("Khảo sát căng thẳng học đường")
                .isApproved(true)
                .questions(json(sampleRequest().getQuestions()))
                .scoringRules(overlappingRulesJson())
                .build();

        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(8)).thenReturn(Optional.of(legacy));

        assertThatThrownBy(() -> surveyService.activateSurvey(adminUser, 8))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SURVEY_INVALID_SCORING);
        verify(surveyRepository, org.mockito.Mockito.never()).deactivateAllOtherActiveSurveys(any());
    }

    @Test
    void activateSurvey_missingScoringRules_throwsInvalidScoring() {
        Survey noRules = Survey.builder().surveyId(10).isApproved(true).build();
        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(noRules));

        assertThatThrownBy(() -> surveyService.activateSurvey(adminUser, 10))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SURVEY_INVALID_SCORING);
    }

    @Test
    void activateSurvey_whenNotApproved_throwsConflict() {
        Survey draft = Survey.builder()
                .surveyId(10)
                .isApproved(false)
                .build();

        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> surveyService.activateSurvey(adminUser, 10))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SURVEY_ACTIVE_VERSION_CONFLICT);
    }

    @Test
    void getSurveyDetail_asStudent_whenNotApproved_throwsNotApproved() {
        Survey draft = Survey.builder()
                .surveyId(10)
                .isApproved(false)
                .build();

        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> surveyService.getSurveyDetail(studentUser, 10))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SURVEY_NOT_APPROVED);
    }

    // =========================================================================
    // SE1-25 & SE1-26 TESTS
    // =========================================================================

    private Survey sampleApprovedSurvey() {
        return Survey.builder()
                .surveyId(10)
                .title("Khảo sát căng thẳng học đường")
                .version("v1.0")
                .isApproved(true)
                .isActiveVersion(true)
                .questions("[{\"id\":\"q1\",\"order\":1,\"content\":\"Lo lắng?\",\"isRequired\":true,\"options\":[{\"id\":\"opt1\",\"text\":\"Không\",\"score\":0},{\"id\":\"opt2\",\"text\":\"Có\",\"score\":3}]}]")
                .scoringRules("{\"maxScore\":3,\"thresholds\":[{\"minScore\":0,\"maxScore\":1,\"level\":\"Bình thường\",\"description\":\"Ổn\",\"recommendation\":\"Duy trì\"},{\"minScore\":2,\"maxScore\":3,\"level\":\"Căng thẳng\",\"description\":\"Cần hỗ trợ\",\"recommendation\":\"Nên gặp chuyên viên\"}]}")
                .build();
    }

    @Test
    void submitSurvey_allRequiredAnswered_calculatesScoreAndComplete() {
        Survey survey = sampleApprovedSurvey();
        when(studentRepository.findById(3)).thenReturn(Optional.of(studentEntity));
        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(survey));
        when(surveyResultRepository.save(any(com.se100.se100backend.entity.SurveyResult.class))).thenAnswer(invocation -> {
            com.se100.se100backend.entity.SurveyResult r = invocation.getArgument(0);
            r.setResultId(100);
            r.setCreatedAt(LocalDateTime.now());
            return r;
        });

        SubmitSurveyRequest request = SubmitSurveyRequest.builder()
                .surveyId(10)
                .answers(List.of(
                        SurveyAnswerItemDto.builder().questionId("q1").optionId("opt2").score(3).build()
                ))
                .build();

        SurveyResultResponse response = surveyService.submitSurvey(studentUser, request);

        assertThat(response.getResultId()).isEqualTo(100);
        assertThat(response.getStatus()).isEqualTo(com.se100.se100backend.enums.SurveyResultStatus.COMPLETE);
        assertThat(response.getScore()).isEqualTo(3.0);
        assertThat(response.getLevel()).isEqualTo("Căng thẳng");
        assertThat(response.getRecommendation()).isEqualTo("Nên gặp chuyên viên");
        assertThat(response.getDisclaimer()).isEqualTo(SurveyServiceImpl.DISCLAIMER_TEXT);
        verify(systemLogService).log(eq(studentUser), eq("SURVEY_SUBMIT"), eq("Survey_Results"), eq(100), eq(LogResult.SUCCESS), anyString());
    }

    @Test
    void submitSurvey_missingRequiredQuestion_marksIncompleteAndNullScore() {
        Survey survey = sampleApprovedSurvey();
        when(studentRepository.findById(3)).thenReturn(Optional.of(studentEntity));
        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(survey));
        when(surveyResultRepository.save(any(com.se100.se100backend.entity.SurveyResult.class))).thenAnswer(invocation -> {
            com.se100.se100backend.entity.SurveyResult r = invocation.getArgument(0);
            r.setResultId(101);
            r.setCreatedAt(LocalDateTime.now());
            return r;
        });

        // Không trả lời câu bắt buộc q1
        SubmitSurveyRequest request = SubmitSurveyRequest.builder()
                .surveyId(10)
                .answers(List.of())
                .build();

        SurveyResultResponse response = surveyService.submitSurvey(studentUser, request);

        assertThat(response.getStatus()).isEqualTo(com.se100.se100backend.enums.SurveyResultStatus.INCOMPLETE);
        assertThat(response.getScore()).isNull();
    }

    @Test
    void submitSurvey_unapprovedSurvey_throwsSurveyNotApproved() {
        Survey unapproved = Survey.builder()
                .surveyId(10)
                .isApproved(false)
                .build();

        when(studentRepository.findById(3)).thenReturn(Optional.of(studentEntity));
        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(unapproved));

        SubmitSurveyRequest request = SubmitSurveyRequest.builder()
                .surveyId(10)
                .answers(List.of(SurveyAnswerItemDto.builder().questionId("q1").optionId("opt1").score(0).build()))
                .build();

        assertThatThrownBy(() -> surveyService.submitSurvey(studentUser, request))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SURVEY_NOT_APPROVED);
    }

    @Test
    void getMyLatestResult_success() {
        Survey survey = sampleApprovedSurvey();
        com.se100.se100backend.entity.SurveyResult result = com.se100.se100backend.entity.SurveyResult.builder()
                .resultId(100)
                .student(studentEntity)
                .survey(survey)
                .score(1.0)
                .status(com.se100.se100backend.enums.SurveyResultStatus.COMPLETE)
                .build();
        result.setCreatedAt(LocalDateTime.now());

        when(surveyResultRepository.findFirstByStudent_StudentIdAndDeletedAtIsNullOrderByCreatedAtDesc(3))
                .thenReturn(Optional.of(result));

        SurveyResultResponse response = surveyService.getMyLatestResult(studentUser);

        assertThat(response.getResultId()).isEqualTo(100);
        assertThat(response.getStudentId()).isEqualTo(3);
        assertThat(response.getScore()).isEqualTo(1.0);
        assertThat(response.getLevel()).isEqualTo("Bình thường");
    }

    @Test
    void getStudentResultsForCounselor_asCounselor_success() {
        Survey survey = sampleApprovedSurvey();
        com.se100.se100backend.entity.SurveyResult result = com.se100.se100backend.entity.SurveyResult.builder()
                .resultId(100)
                .student(studentEntity)
                .survey(survey)
                .score(2.0)
                .status(com.se100.se100backend.enums.SurveyResultStatus.COMPLETE)
                .build();
        result.setCreatedAt(LocalDateTime.now());

        when(surveyResultRepository.findByStudent_StudentIdAndDeletedAtIsNullOrderByCreatedAtDesc(3))
                .thenReturn(List.of(result));
        when(supportProfileRepository.existsByStudentStudentIdAndAssignedCounselorCounselorId(3, 2)).thenReturn(true);

        List<SurveyResultResponse> responses = surveyService.getStudentResultsForCounselor(counselorUser, 3);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getResultId()).isEqualTo(100);
    }

    @Test
    void getResultDetail_asOtherStudent_throwsUnauthorized() {
        User otherStudent = User.builder().userId(99).username("other").role(UserRole.STUDENT).build();
        Survey survey = sampleApprovedSurvey();
        com.se100.se100backend.entity.SurveyResult result = com.se100.se100backend.entity.SurveyResult.builder()
                .resultId(100)
                .student(studentEntity) // owned by studentId=3
                .survey(survey)
                .build();

        when(surveyResultRepository.findByResultIdAndDeletedAtIsNull(100)).thenReturn(Optional.of(result));

        assertThatThrownBy(() -> surveyService.getResultDetail(otherStudent, 100))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED);
    }

    @Test
    void listAllResultsForStaff_filtersBySurveyStatusAndKeyword() {
        Survey survey1 = sampleApprovedSurvey();
        Survey survey2 = Survey.builder()
                .surveyId(20)
                .title("Khảo sát giấc ngủ")
                .version("v1.0")
                .isApproved(true)
                .isActiveVersion(true)
                .scoringRules("{\"maxScore\":3,\"thresholds\":[{\"minScore\":0,\"maxScore\":3,\"level\":\"Bình thường\",\"description\":\"Ổn\"}]}")
                .build();

        com.se100.se100backend.entity.SurveyResult r1 = com.se100.se100backend.entity.SurveyResult.builder()
                .resultId(101)
                .student(studentEntity) // 21520003, Lê Văn C
                .survey(survey1)
                .score(3.0)
                .status(com.se100.se100backend.enums.SurveyResultStatus.COMPLETE)
                .build();
        r1.setCreatedAt(LocalDateTime.now());

        com.se100.se100backend.entity.Student student2 = com.se100.se100backend.entity.Student.builder()
                .studentId(4)
                .studentCode("22520999")
                .fullName("Nguyễn Thị D")
                .build();
        com.se100.se100backend.entity.SurveyResult r2 = com.se100.se100backend.entity.SurveyResult.builder()
                .resultId(102)
                .student(student2)
                .survey(survey2)
                .score(null)
                .status(com.se100.se100backend.enums.SurveyResultStatus.INCOMPLETE)
                .build();
        r2.setCreatedAt(LocalDateTime.now().minusMinutes(5));

        when(surveyResultRepository.findAllActiveWithStudentAndSurveyOrderByCreatedAtDesc())
                .thenReturn(List.of(r1, r2));
        when(supportProfileRepository.findStudentIdsByCounselorId(2)).thenReturn(java.util.Set.of(3, 4));

        assertThat(surveyService.listAllResultsForStaff(counselorUser, null, null, null)).hasSize(2);
        assertThat(surveyService.listAllResultsForStaff(counselorUser, 10, null, null))
                .extracting(SurveyResultResponse::getResultId)
                .containsExactly(101);
        assertThat(surveyService.listAllResultsForStaff(counselorUser, null, com.se100.se100backend.enums.SurveyResultStatus.INCOMPLETE, null))
                .extracting(SurveyResultResponse::getResultId)
                .containsExactly(102);
        assertThat(surveyService.listAllResultsForStaff(counselorUser, null, null, "22520999"))
                .extracting(SurveyResultResponse::getStudentCode)
                .containsExactly("22520999");
        assertThat(surveyService.listAllResultsForStaff(counselorUser, null, null, "LÊ VĂN C"))
                .extracting(SurveyResultResponse::getResultId)
                .containsExactly(101);
    }

    @Test
    void listAllResultsForStaff_onlyAssignedStudents() {
        SurveyResult mine = SurveyResult.builder().resultId(201).student(studentEntity).survey(sampleApprovedSurvey()).build();
        mine.setCreatedAt(LocalDateTime.now());
        SurveyResult other = SurveyResult.builder().resultId(202)
                .student(Student.builder().studentId(9).studentCode("22520009").fullName("Người khác").build())
                .survey(sampleApprovedSurvey()).build();
        other.setCreatedAt(LocalDateTime.now());
        when(surveyResultRepository.findAllActiveWithStudentAndSurveyOrderByCreatedAtDesc()).thenReturn(List.of(mine, other));
        when(supportProfileRepository.findStudentIdsByCounselorId(2)).thenReturn(java.util.Set.of(3));

        assertThat(surveyService.listAllResultsForStaff(counselorUser, null, null, null))
                .extracting(SurveyResultResponse::getResultId)
                .containsExactly(201);
    }

    @Test
    void getStudentResultsForCounselor_notAssigned_throwsAccessDenied() {
        when(supportProfileRepository.existsByStudentStudentIdAndAssignedCounselorCounselorId(3, 2)).thenReturn(false);

        assertThatThrownBy(() -> surveyService.getStudentResultsForCounselor(counselorUser, 3))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SURVEY_RESULT_ACCESS_DENIED);
        verify(surveyResultRepository, org.mockito.Mockito.never()).findByStudent_StudentIdAndDeletedAtIsNullOrderByCreatedAtDesc(any());
        verify(systemLogService).log(eq(counselorUser), eq("SURVEY_RESULT_VIEW"), eq("Students"), eq(3), eq(LogResult.DENIED), anyString());
    }

    @Test
    void getResultDetail_counselorAccessDependsOnAssignment() {
        SurveyResult result = SurveyResult.builder().resultId(60).student(studentEntity).survey(sampleApprovedSurvey()).build();
        result.setCreatedAt(LocalDateTime.now());
        when(surveyResultRepository.findByResultIdAndDeletedAtIsNull(60)).thenReturn(Optional.of(result));

        when(supportProfileRepository.existsByStudentStudentIdAndAssignedCounselorCounselorId(3, 2)).thenReturn(false);
        assertThatThrownBy(() -> surveyService.getResultDetail(counselorUser, 60))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SURVEY_RESULT_ACCESS_DENIED);

        when(supportProfileRepository.existsByStudentStudentIdAndAssignedCounselorCounselorId(3, 2)).thenReturn(true);
        assertThat(surveyService.getResultDetail(counselorUser, 60).getResultId()).isEqualTo(60);
    }

    @Test
    void listAllResultsForStaff_asStudent_isUnauthorized() {
        assertThatThrownBy(() -> surveyService.listAllResultsForStaff(studentUser, null, null, null))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED);
    }

    @Test
    void adminCannotReadStudentSurveyResults() {
        // 9.1: kết quả khảo sát là dữ liệu tâm lý, chỉ chuyên viên hoặc chính sinh viên xem
        SurveyResult result = SurveyResult.builder().resultId(50)
                .student(Student.builder().studentId(3).build()).build();
        when(surveyResultRepository.findByResultIdAndDeletedAtIsNull(50)).thenReturn(Optional.of(result));

        assertThatThrownBy(() -> surveyService.getResultDetail(adminUser, 50)).isInstanceOf(AppException.class);
        assertThatThrownBy(() -> surveyService.getStudentResultsForCounselor(adminUser, 3)).isInstanceOf(AppException.class);
        assertThatThrownBy(() -> surveyService.listAllResultsForStaff(adminUser, null, null, null)).isInstanceOf(AppException.class);
        User otherStudent = User.builder().userId(99).role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();
        assertThatThrownBy(() -> surveyService.getResultDetail(otherStudent, 50)).isInstanceOf(AppException.class);
    }

    // ---------- Chấm điểm phía server & quy chuẩn bộ khảo sát ----------

    private void stubSubmit() {
        when(studentRepository.findById(3)).thenReturn(Optional.of(studentEntity));
        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(sampleApprovedSurvey()));
        lenient().when(surveyResultRepository.save(any(com.se100.se100backend.entity.SurveyResult.class))).thenAnswer(invocation -> {
            com.se100.se100backend.entity.SurveyResult r = invocation.getArgument(0);
            r.setResultId(200);
            r.setCreatedAt(LocalDateTime.now());
            return r;
        });
    }

    private SubmitSurveyRequest answer(String questionId, String optionId, int claimedScore) {
        return SubmitSurveyRequest.builder().surveyId(10)
                .answers(List.of(SurveyAnswerItemDto.builder().questionId(questionId).optionId(optionId).score(claimedScore).build()))
                .build();
    }

    @Test
    void submitSurvey_ignoresScoreSentByClient() {
        stubSubmit();
        // opt1 có điểm 0 trong bộ đề, client cố gửi 99
        SurveyResultResponse response = surveyService.submitSurvey(studentUser, answer("q1", "opt1", 99));
        assertThat(response.getScore()).isEqualTo(0.0);
        assertThat(response.getLevel()).isEqualTo("Bình thường");
    }

    @Test
    void submitSurvey_rejectsUnknownOptionOrQuestionOrDuplicate() {
        stubSubmit();
        assertThatThrownBy(() -> surveyService.submitSurvey(studentUser, answer("q1", "khong-co", 0)))
                .isInstanceOf(AppException.class).extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.SURVEY_INVALID_QUESTIONS);
        assertThatThrownBy(() -> surveyService.submitSurvey(studentUser, answer("q9", "opt1", 0)))
                .isInstanceOf(AppException.class).extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.SURVEY_INVALID_QUESTIONS);
        SubmitSurveyRequest duplicate = SubmitSurveyRequest.builder().surveyId(10).answers(List.of(
                SurveyAnswerItemDto.builder().questionId("q1").optionId("opt1").build(),
                SurveyAnswerItemDto.builder().questionId("q1").optionId("opt2").build())).build();
        assertThatThrownBy(() -> surveyService.submitSurvey(studentUser, duplicate))
                .isInstanceOf(AppException.class).extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.SURVEY_INVALID_QUESTIONS);
        verify(surveyResultRepository, never()).save(any());
    }

    private static ScoreThresholdDto th(int min, int max) {
        return ScoreThresholdDto.builder().minScore(min).maxScore(max).level("L" + min).description("d").build();
    }

    private void assertInvalid(CreateSurveyRequest request, ErrorCode code) {
        assertThatThrownBy(() -> surveyService.createSurvey(adminUser, request))
                .isInstanceOf(AppException.class).extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(code);
    }

    @Test
    void createSurvey_rejectsGapOverlapOrWrongMaxScore() {
        CreateSurveyRequest gap = sampleRequest();
        gap.getScoringRules().setThresholds(List.of(th(0, 0), th(2, 3)));
        assertInvalid(gap, ErrorCode.SURVEY_INVALID_SCORING);

        CreateSurveyRequest overlap = sampleRequest();
        overlap.getScoringRules().setThresholds(List.of(th(0, 2), th(2, 3)));
        assertInvalid(overlap, ErrorCode.SURVEY_INVALID_SCORING);

        CreateSurveyRequest shortEnd = sampleRequest();
        shortEnd.getScoringRules().setThresholds(List.of(th(0, 1), th(2, 2)));
        assertInvalid(shortEnd, ErrorCode.SURVEY_INVALID_SCORING);

        CreateSurveyRequest wrongMax = sampleRequest();
        wrongMax.getScoringRules().setMaxScore(10);
        assertInvalid(wrongMax, ErrorCode.SURVEY_INVALID_SCORING);
        verify(surveyRepository, never()).save(any());
    }

    @Test
    void createSurvey_rejectsDuplicateIdsAndNegativeScores() {
        CreateSurveyRequest dupOption = sampleRequest();
        dupOption.getQuestions().get(0).getOptions().get(1).setId("opt1");
        assertInvalid(dupOption, ErrorCode.SURVEY_INVALID_QUESTIONS);

        CreateSurveyRequest negative = sampleRequest();
        negative.getQuestions().get(0).getOptions().get(0).setScore(-1);
        assertInvalid(negative, ErrorCode.SURVEY_INVALID_QUESTIONS);
    }

    @Test
    void submitSurvey_stripsLegacySampleSuffixFromThresholdDescription() {
        Survey legacySurvey = Survey.builder()
                .surveyId(10)
                .title("Khảo sát sàng lọc")
                .source("SEED")
                .version("v1.0")
                .isApproved(true)
                .isActiveVersion(true)
                .questions("""
                        [{"id":"q1","order":1,"content":"Câu 1","isRequired":true,"options":[{"id":"opt1","text":"Ít","score":1}]}]
                        """)
                .scoringRules("""
                        {"maxScore":3,"thresholds":[{"minScore":0,"maxScore":3,"level":"Căng thẳng nhẹ","description":"Mức độ ghi nhận: Căng thẳng nhẹ (Dữ liệu mẫu tham khảo)","recommendation":"Nghỉ ngơi"}]}
                        """)
                .build();
        when(studentRepository.findById(3)).thenReturn(Optional.of(studentEntity));
        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(legacySurvey));
        when(surveyResultRepository.save(any(SurveyResult.class))).thenAnswer(invocation -> {
            SurveyResult r = invocation.getArgument(0);
            r.setResultId(201);
            r.setCreatedAt(LocalDateTime.now());
            return r;
        });

        SurveyResultResponse response = surveyService.submitSurvey(studentUser, answer("q1", "opt1", 1));

        assertThat(response.getLevelDescription()).isEqualTo("Mức độ ghi nhận: Căng thẳng nhẹ");
        assertThat(response.getLevelDescription()).doesNotContain("Dữ liệu mẫu tham khảo");
    }
}
