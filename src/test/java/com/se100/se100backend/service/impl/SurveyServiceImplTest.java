package com.se100.se100backend.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.se100.se100backend.dto.survey.*;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.Survey;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.SurveyRepository;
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
    private CounselorRepository counselorRepository;

    @Mock
    private SystemLogService systemLogService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private SurveyServiceImpl surveyService;

    private User adminUser;
    private User counselorUser;
    private Counselor counselorEntity;
    private User studentUser;

    @BeforeEach
    void setUp() {
        surveyService = new SurveyServiceImpl(surveyRepository, counselorRepository, systemLogService, objectMapper);

        adminUser = User.builder().userId(1).username("admin").role(UserRole.ADMIN).status(UserStatus.ACTIVE).build();
        counselorUser = User.builder().userId(2).username("counselor").role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
        counselorEntity = Counselor.builder().counselorId(2).user(counselorUser).fullName("ThS. Nguyễn Văn Tâm").build();
        studentUser = User.builder().userId(3).username("student").role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();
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
                .build();

        when(surveyRepository.findBySurveyIdAndDeletedAtIsNull(10)).thenReturn(Optional.of(approved));
        when(surveyRepository.save(any(Survey.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SurveyResponse response = surveyService.activateSurvey(adminUser, 10);

        assertThat(response.getIsActiveVersion()).isTrue();
        verify(surveyRepository).deactivateOtherVersions("Khảo sát căng thẳng học đường", 10);
        verify(systemLogService).log(eq(adminUser), eq("SURVEY_ACTIVATE"), eq("Surveys"), eq(10), eq(LogResult.SUCCESS), anyString());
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
}
