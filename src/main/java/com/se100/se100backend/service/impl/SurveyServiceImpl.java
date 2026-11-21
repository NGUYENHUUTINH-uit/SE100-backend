package com.se100.se100backend.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.se100.se100backend.dto.survey.*;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.Survey;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.SurveyRepository;
import com.se100.se100backend.service.SurveyService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

@Slf4j
@Service
public class SurveyServiceImpl implements SurveyService {

    private static final String TARGET_ENTITY = "Surveys";
    private static final String ACTION_CREATE = "SURVEY_CREATE";
    private static final String ACTION_APPROVE = "SURVEY_APPROVE";
    private static final String ACTION_ACTIVATE = "SURVEY_ACTIVATE";

    private final SurveyRepository surveyRepository;
    private final CounselorRepository counselorRepository;
    private final SystemLogService systemLogService;
    private final ObjectMapper objectMapper;

    public SurveyServiceImpl(SurveyRepository surveyRepository,
                             CounselorRepository counselorRepository,
                             SystemLogService systemLogService,
                             ObjectMapper objectMapper) {
        this.surveyRepository = surveyRepository;
        this.counselorRepository = counselorRepository;
        this.systemLogService = systemLogService;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper().findAndRegisterModules();
    }

    @Override
    @Transactional
    public SurveyResponse createSurvey(User user, CreateSurveyRequest request) {
        if (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.COUNSELOR) {
            throw new AppException(ErrorCode.STAFF_ONLY);
        }

        // Kiểm tra tính duy nhất của (Title, Version)
        if (surveyRepository.findByTitleAndVersionAndDeletedAtIsNull(request.getTitle(), request.getVersion()).isPresent()) {
            throw new AppException(ErrorCode.SURVEY_ALREADY_EXISTS);
        }

        String questionsJson;
        String scoringRulesJson;
        try {
            questionsJson = objectMapper.writeValueAsString(request.getQuestions());
            scoringRulesJson = objectMapper.writeValueAsString(request.getScoringRules());
        } catch (JsonProcessingException e) {
            log.error("Lỗi parse JSON câu hỏi hoặc quy tắc tính điểm: {}", e.getMessage());
            throw new AppException(ErrorCode.SURVEY_INVALID_QUESTIONS);
        }

        Survey survey = Survey.builder()
                .title(request.getTitle().trim())
                .source(request.getSource() != null ? request.getSource().trim() : null)
                .version(request.getVersion().trim())
                .questions(questionsJson)
                .scoringRules(scoringRulesJson)
                .createdBy(user)
                .isApproved(false)
                .isActiveVersion(false)
                .build();

        Survey saved = surveyRepository.save(survey);
        systemLogService.log(user, ACTION_CREATE, TARGET_ENTITY, saved.getSurveyId(), LogResult.SUCCESS,
                "Tạo bản nháp bộ khảo sát: " + saved.getTitle() + " " + saved.getVersion());

        return toResponse(saved);
    }

    @Override
    @Transactional
    public SurveyResponse approveSurvey(User user, Integer surveyId) {
        // Quyết định số 4: CHỈ DUY NHẤT Chuyên viên tâm lý mới có thẩm quyền phê duyệt
        if (user.getRole() != UserRole.COUNSELOR) {
            systemLogService.log(user, ACTION_APPROVE, TARGET_ENTITY, surveyId, LogResult.DENIED,
                    "Từ chối quyền: Người duyệt không phải là Chuyên viên tâm lý");
            throw new AppException(ErrorCode.COUNSELOR_ONLY_APPROVE);
        }

        Counselor counselor = counselorRepository.findById(user.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.COUNSELOR_NOT_FOUND));

        Survey survey = surveyRepository.findBySurveyIdAndDeletedAtIsNull(surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.SURVEY_NOT_FOUND));

        if (Boolean.TRUE.equals(survey.getIsApproved())) {
            throw new AppException(ErrorCode.SURVEY_ALREADY_APPROVED);
        }

        survey.setIsApproved(true);
        survey.setApprovedBy(counselor);
        survey.setApprovedAt(LocalDateTime.now());

        Survey updated = surveyRepository.save(survey);
        systemLogService.log(user, ACTION_APPROVE, TARGET_ENTITY, updated.getSurveyId(), LogResult.SUCCESS,
                "Chuyên viên phê duyệt bộ khảo sát: " + updated.getTitle() + " " + updated.getVersion());

        return toResponse(updated);
    }

    @Override
    @Transactional
    public SurveyResponse activateSurvey(User user, Integer surveyId) {
        if (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.COUNSELOR) {
            throw new AppException(ErrorCode.STAFF_ONLY);
        }

        Survey survey = surveyRepository.findBySurveyIdAndDeletedAtIsNull(surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.SURVEY_NOT_FOUND));

        // Bắt buộc phải là phiên bản đã duyệt mới được kích hoạt (FR-12)
        if (!Boolean.TRUE.equals(survey.getIsApproved())) {
            throw new AppException(ErrorCode.SURVEY_ACTIVE_VERSION_CONFLICT);
        }

        // Hủy kích hoạt các phiên bản khác của cùng bộ đề
        surveyRepository.deactivateOtherVersions(survey.getTitle(), survey.getSurveyId());

        survey.setIsActiveVersion(true);
        Survey updated = surveyRepository.save(survey);

        systemLogService.log(user, ACTION_ACTIVATE, TARGET_ENTITY, updated.getSurveyId(), LogResult.SUCCESS,
                "Kích hoạt phiên bản hoạt động: " + updated.getTitle() + " " + updated.getVersion());

        return toResponse(updated);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SurveyResponse> listAllSurveys(User user) {
        if (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.COUNSELOR) {
            throw new AppException(ErrorCode.STAFF_ONLY);
        }
        return surveyRepository.findByDeletedAtIsNullOrderByCreatedAtDesc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SurveyResponse> listActiveSurveysForStudent() {
        return surveyRepository.findByIsApprovedTrueAndIsActiveVersionTrueAndDeletedAtIsNull().stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public SurveyResponse getActiveSurveyForStudent() {
        Survey survey = surveyRepository.findFirstByIsApprovedTrueAndIsActiveVersionTrueAndDeletedAtIsNullOrderByCreatedAtDesc()
                .orElseThrow(() -> new AppException(ErrorCode.SURVEY_NOT_FOUND));
        return toResponse(survey);
    }

    @Override
    @Transactional(readOnly = true)
    public SurveyResponse getSurveyDetail(User user, Integer surveyId) {
        Survey survey = surveyRepository.findBySurveyIdAndDeletedAtIsNull(surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.SURVEY_NOT_FOUND));

        // Nếu là sinh viên, chỉ cho xem bộ đề đã được phê duyệt
        if (user.getRole() == UserRole.STUDENT && !Boolean.TRUE.equals(survey.getIsApproved())) {
            throw new AppException(ErrorCode.SURVEY_NOT_APPROVED);
        }

        return toResponse(survey);
    }

    private SurveyResponse toResponse(Survey survey) {
        List<SurveyQuestionDto> questions = Collections.emptyList();
        ScoringRulesDto scoringRules = null;

        try {
            if (survey.getQuestions() != null) {
                questions = objectMapper.readValue(survey.getQuestions(), new TypeReference<>() {});
            }
            if (survey.getScoringRules() != null) {
                scoringRules = objectMapper.readValue(survey.getScoringRules(), ScoringRulesDto.class);
            }
        } catch (JsonProcessingException e) {
            log.warn("Lỗi đọc JSON câu hỏi/thang điểm của khảo sát ID {}: {}", survey.getSurveyId(), e.getMessage());
        }

        return SurveyResponse.builder()
                .surveyId(survey.getSurveyId())
                .title(survey.getTitle())
                .source(survey.getSource())
                .version(survey.getVersion())
                .questions(questions)
                .scoringRules(scoringRules)
                .createdById(survey.getCreatedBy() != null ? survey.getCreatedBy().getUserId() : null)
                .createdByName(survey.getCreatedBy() != null ? survey.getCreatedBy().getUsername() : null)
                .isApproved(survey.getIsApproved())
                .approvedById(survey.getApprovedBy() != null ? survey.getApprovedBy().getCounselorId() : null)
                .approvedByName(survey.getApprovedBy() != null ? survey.getApprovedBy().getFullName() : null)
                .approvedAt(survey.getApprovedAt())
                .isActiveVersion(survey.getIsActiveVersion())
                .createdAt(survey.getCreatedAt())
                .updatedAt(survey.getUpdatedAt())
                .build();
    }
}
