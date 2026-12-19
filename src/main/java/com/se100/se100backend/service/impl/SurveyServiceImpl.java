package com.se100.se100backend.service.impl;


import com.se100.se100backend.config.TimeConfig;import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.se100.se100backend.dto.survey.*;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.SurveyResultStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.SupportProfileRepository;
import com.se100.se100backend.repository.SurveyRepository;
import com.se100.se100backend.repository.SurveyResultRepository;
import com.se100.se100backend.service.SurveyService;
import com.se100.se100backend.service.SystemLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
public class SurveyServiceImpl implements SurveyService {

    private static final Pattern LEGACY_SAMPLE_SUFFIX_PATTERN =
            Pattern.compile("\\s*\\(Dữ liệu mẫu tham khảo\\)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final String TARGET_ENTITY = "Surveys";
    private static final String TARGET_RESULT_ENTITY = "Survey_Results";
    private static final String ACTION_CREATE = "SURVEY_CREATE";
    private static final String ACTION_UPDATE = "SURVEY_UPDATE";
    private static final String ACTION_DELETE = "SURVEY_DELETE";
    private static final String ACTION_APPROVE = "SURVEY_APPROVE";
    private static final String ACTION_ACTIVATE = "SURVEY_ACTIVATE";
    private static final String ACTION_DEACTIVATE = "SURVEY_DEACTIVATE";
    private static final String ACTION_SUBMIT = "SURVEY_SUBMIT";

    public static final String DISCLAIMER_TEXT =
            "Kết quả khảo sát chỉ mang tính chất mẫu tham khảo để trao đổi với chuyên viên tâm lý, không phải là chẩn đoán y khoa.";

    private final SurveyRepository surveyRepository;
    private final SurveyResultRepository surveyResultRepository;
    private final StudentRepository studentRepository;
    private final CounselorRepository counselorRepository;
    private final SupportProfileRepository supportProfileRepository;
    private final SystemLogService systemLogService;
    private final ObjectMapper objectMapper;

    public SurveyServiceImpl(SurveyRepository surveyRepository,
                             SurveyResultRepository surveyResultRepository,
                             StudentRepository studentRepository,
                             CounselorRepository counselorRepository,
                             SupportProfileRepository supportProfileRepository,
                             SystemLogService systemLogService,
                             ObjectMapper objectMapper) {
        this.surveyRepository = surveyRepository;
        this.surveyResultRepository = surveyResultRepository;
        this.studentRepository = studentRepository;
        this.counselorRepository = counselorRepository;
        this.supportProfileRepository = supportProfileRepository;
        this.systemLogService = systemLogService;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper().findAndRegisterModules();
    }

    @Override
    @Transactional
    public SurveyResponse createSurvey(User user, CreateSurveyRequest request) {
        if (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.COUNSELOR) {
            throw new AppException(ErrorCode.STAFF_ONLY);
        }

        String normalizedTitle = request.getTitle().trim();
        String normalizedVersion = request.getVersion().trim();

        // Kiểm tra tính duy nhất của (Title, Version) sau khi trim
        if (surveyRepository.findByTitleAndVersionAndDeletedAtIsNull(normalizedTitle, normalizedVersion).isPresent()) {
            throw new AppException(ErrorCode.SURVEY_ALREADY_EXISTS);
        }

        validateSurveyStructure(request.getQuestions(), request.getScoringRules());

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
                .title(normalizedTitle)
                .source(request.getSource() != null ? request.getSource().trim() : null)
                .version(normalizedVersion)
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
    public SurveyResponse updateSurvey(User user, Integer surveyId, CreateSurveyRequest request) {
        if (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.COUNSELOR) {
            throw new AppException(ErrorCode.STAFF_ONLY);
        }

        Survey survey = surveyRepository.findBySurveyIdAndDeletedAtIsNull(surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.SURVEY_NOT_FOUND));

        if (Boolean.TRUE.equals(survey.getIsApproved())) {
            throw new AppException(ErrorCode.SURVEY_EDIT_APPROVED_FORBIDDEN);
        }

        String normalizedTitle = request.getTitle().trim();
        String normalizedVersion = request.getVersion().trim();
        if (surveyRepository.findByTitleAndVersionAndDeletedAtIsNullAndSurveyIdNot(
                normalizedTitle, normalizedVersion, surveyId).isPresent()) {
            throw new AppException(ErrorCode.SURVEY_ALREADY_EXISTS);
        }

        validateSurveyStructure(request.getQuestions(), request.getScoringRules());

        String questionsJson;
        String scoringRulesJson;
        try {
            questionsJson = objectMapper.writeValueAsString(request.getQuestions());
            scoringRulesJson = objectMapper.writeValueAsString(request.getScoringRules());
        } catch (JsonProcessingException e) {
            log.error("Lỗi parse JSON câu hỏi hoặc quy tắc tính điểm: {}", e.getMessage());
            throw new AppException(ErrorCode.SURVEY_INVALID_QUESTIONS);
        }

        survey.setTitle(normalizedTitle);
        survey.setSource(request.getSource() != null ? request.getSource().trim() : null);
        survey.setVersion(normalizedVersion);
        survey.setQuestions(questionsJson);
        survey.setScoringRules(scoringRulesJson);
        survey.setUpdatedAt(LocalDateTime.now(TimeConfig.DEFAULT_ZONE));

        Survey saved = surveyRepository.save(survey);
        systemLogService.log(user, ACTION_UPDATE, TARGET_ENTITY, saved.getSurveyId(), LogResult.SUCCESS,
                "Cập nhật bản nháp bộ khảo sát: " + saved.getTitle() + " " + saved.getVersion());

        return toResponse(saved);
    }

    @Override
    @Transactional
    public void deleteSurvey(User user, Integer surveyId) {
        if (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.COUNSELOR) {
            throw new AppException(ErrorCode.STAFF_ONLY);
        }

        Survey survey = surveyRepository.findBySurveyIdAndDeletedAtIsNull(surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.SURVEY_NOT_FOUND));

        if (Boolean.TRUE.equals(survey.getIsActiveVersion())) {
            throw new AppException(ErrorCode.SURVEY_DELETE_ACTIVE_FORBIDDEN);
        }

        survey.setDeletedAt(LocalDateTime.now(TimeConfig.DEFAULT_ZONE));
        survey.setIsActiveVersion(false);
        surveyRepository.save(survey);

        systemLogService.log(user, ACTION_DELETE, TARGET_ENTITY, survey.getSurveyId(), LogResult.SUCCESS,
                "Xóa mềm bộ khảo sát: " + survey.getTitle() + " " + survey.getVersion());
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
        ensureStoredStructureValid(survey);

        survey.setIsApproved(true);
        survey.setApprovedBy(counselor);
        survey.setApprovedAt(LocalDateTime.now(TimeConfig.DEFAULT_ZONE));

        Survey updated = surveyRepository.save(survey);
        systemLogService.log(user, ACTION_APPROVE, TARGET_ENTITY, updated.getSurveyId(), LogResult.SUCCESS,
                "Chuyên viên phê duyệt bộ khảo sát: " + updated.getTitle() + " " + updated.getVersion());

        return toResponse(updated);
    }

    @Override
    @Transactional
    public SurveyResponse activateSurvey(User user, Integer surveyId) {
        // Phương án A: CHỈ Quản trị viên (ADMIN) mới có quyền kích hoạt bộ khảo sát
        if (user.getRole() != UserRole.ADMIN) {
            systemLogService.log(user, ACTION_ACTIVATE, TARGET_ENTITY, surveyId, LogResult.DENIED,
                    "Từ chối quyền: Chỉ quản trị viên mới có quyền kích hoạt bộ khảo sát");
            throw new AppException(ErrorCode.ADMIN_ONLY_ACTIVATE);
        }

        Survey survey = surveyRepository.findBySurveyIdAndDeletedAtIsNull(surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.SURVEY_NOT_FOUND));

        // Bắt buộc phải là phiên bản đã duyệt mới được kích hoạt (FR-12)
        if (!Boolean.TRUE.equals(survey.getIsApproved())) {
            throw new AppException(ErrorCode.SURVEY_ACTIVE_VERSION_CONFLICT);
        }
        ensureStoredStructureValid(survey);

        // Duy nhất 1 bộ khảo sát hoạt động trên toàn hệ thống
        surveyRepository.deactivateAllOtherActiveSurveys(survey.getSurveyId());

        survey.setIsActiveVersion(true);
        survey.setUpdatedAt(LocalDateTime.now(TimeConfig.DEFAULT_ZONE));
        Survey updated = surveyRepository.save(survey);

        systemLogService.log(user, ACTION_ACTIVATE, TARGET_ENTITY, updated.getSurveyId(), LogResult.SUCCESS,
                "Kích hoạt bộ khảo sát hoạt động duy nhất toàn hệ thống: " + updated.getTitle() + " " + updated.getVersion());

        return toResponse(updated);
    }

    @Override
    @Transactional
    public SurveyResponse deactivateSurvey(User user, Integer surveyId) {
        // Phương án A: CHỈ Quản trị viên (ADMIN) mới có quyền tắt kích hoạt
        if (user.getRole() != UserRole.ADMIN) {
            systemLogService.log(user, ACTION_DEACTIVATE, TARGET_ENTITY, surveyId, LogResult.DENIED,
                    "Từ chối quyền: Chỉ quản trị viên mới có quyền tắt kích hoạt bộ khảo sát");
            throw new AppException(ErrorCode.ADMIN_ONLY_ACTIVATE);
        }

        Survey survey = surveyRepository.findBySurveyIdAndDeletedAtIsNull(surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.SURVEY_NOT_FOUND));

        survey.setIsActiveVersion(false);
        survey.setUpdatedAt(LocalDateTime.now(TimeConfig.DEFAULT_ZONE));
        Survey updated = surveyRepository.save(survey);

        systemLogService.log(user, ACTION_DEACTIVATE, TARGET_ENTITY, updated.getSurveyId(), LogResult.SUCCESS,
                "Tắt kích hoạt bộ khảo sát: " + updated.getTitle() + " " + updated.getVersion());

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

    /**
     * Quy chuẩn bộ khảo sát: id câu hỏi và id lựa chọn không trùng, điểm không âm,
     * maxScore = tổng điểm cao nhất của mọi câu, các ngưỡng phủ kín [0, maxScore] không chồng, không hở.
     */
    static void validateSurveyStructure(List<SurveyQuestionDto> questions, ScoringRulesDto rules) {
        Set<String> questionIds = new java.util.HashSet<>();
        Set<String> optionIds = new java.util.HashSet<>();
        int highestTotal = 0;
        for (SurveyQuestionDto q : questions) {
            if (!questionIds.add(q.getId())) {
                throw new AppException(ErrorCode.SURVEY_INVALID_QUESTIONS, "Trùng id câu hỏi: " + q.getId());
            }
            int best = 0;
            for (SurveyOptionDto o : q.getOptions()) {
                if (!optionIds.add(o.getId())) {
                    throw new AppException(ErrorCode.SURVEY_INVALID_QUESTIONS, "Trùng id lựa chọn: " + o.getId());
                }
                if (o.getScore() < 0) {
                    throw new AppException(ErrorCode.SURVEY_INVALID_QUESTIONS, "Điểm lựa chọn không được âm: " + o.getId());
                }
                best = Math.max(best, o.getScore());
            }
            highestTotal += best;
        }
        if (!rules.getMaxScore().equals(highestTotal)) {
            throw new AppException(ErrorCode.SURVEY_INVALID_SCORING,
                    "maxScore phải bằng tổng điểm cao nhất của các câu (" + highestTotal + ")");
        }
        List<ScoreThresholdDto> sorted = rules.getThresholds().stream()
                .sorted(java.util.Comparator.comparing(ScoreThresholdDto::getMinScore)).toList();
        int expectedMin = 0;
        for (ScoreThresholdDto t : sorted) {
            if (t.getMinScore() != expectedMin || t.getMaxScore() < t.getMinScore()) {
                throw new AppException(ErrorCode.SURVEY_INVALID_SCORING,
                        "Các ngưỡng phải nối tiếp nhau từ 0, không chồng hoặc bỏ sót (lỗi tại ngưỡng bắt đầu " + t.getMinScore() + ")");
            }
            expectedMin = t.getMaxScore() + 1;
        }
        if (expectedMin - 1 != rules.getMaxScore()) {
            throw new AppException(ErrorCode.SURVEY_INVALID_SCORING, "Ngưỡng cuối phải kết thúc ở maxScore (" + rules.getMaxScore() + ")");
        }
    }

    // Bộ đã lưu từ trước khi có kiểm tra ngưỡng (vd. ngưỡng chồng nhau) không được duyệt/kích hoạt.
    private void ensureStoredStructureValid(Survey survey) {
        ScoringRulesDto rules = parseScoringRules(survey.getScoringRules());
        if (rules == null || rules.getMaxScore() == null || rules.getThresholds() == null || rules.getThresholds().isEmpty()) {
            throw new AppException(ErrorCode.SURVEY_INVALID_SCORING, "Bộ khảo sát thiếu quy tắc tính điểm hợp lệ");
        }
        validateSurveyStructure(parseQuestions(survey.getQuestions()), rules);
    }

    // =========================================================================
    // SE1-25 & SE1-26: THỰC HIỆN KHẢO SÁT & XEM KẾT QUẢ KHẢO SÁT
    // =========================================================================

    @Override
    @Transactional
    public SurveyResultResponse submitSurvey(User studentUser, SubmitSurveyRequest request) {
        if (studentUser.getRole() != UserRole.STUDENT) {
            throw new AppException(ErrorCode.STUDENT_ONLY);
        }

        Student student = studentRepository.findById(studentUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.STUDENT_NOT_FOUND));

        Survey survey = surveyRepository.findBySurveyIdAndDeletedAtIsNull(request.getSurveyId())
                .orElseThrow(() -> new AppException(ErrorCode.SURVEY_NOT_FOUND));

        if (!Boolean.TRUE.equals(survey.getIsApproved())) {
            throw new AppException(ErrorCode.SURVEY_NOT_APPROVED);
        }

        List<SurveyQuestionDto> questions = parseQuestions(survey.getQuestions());
        ScoringRulesDto scoringRules = parseScoringRules(survey.getScoringRules());

        // Không tin điểm client gửi: tra điểm theo lựa chọn trong bộ đề, câu/lựa chọn lạ hoặc trả lời trùng câu thì từ chối
        java.util.Map<String, SurveyQuestionDto> questionById = questions.stream()
                .collect(Collectors.toMap(SurveyQuestionDto::getId, q -> q, (a, b) -> a));
        Set<String> answeredQuestionIds = new java.util.HashSet<>();
        List<SurveyAnswerItemDto> scoredAnswers = new java.util.ArrayList<>();
        for (SurveyAnswerItemDto answer : request.getAnswers()) {
            SurveyQuestionDto question = questionById.get(answer.getQuestionId());
            if (question == null || !answeredQuestionIds.add(answer.getQuestionId())) {
                throw new AppException(ErrorCode.SURVEY_INVALID_QUESTIONS, "Câu trả lời không khớp với bộ khảo sát hoặc bị trùng câu hỏi");
            }
            SurveyOptionDto option = question.getOptions().stream()
                    .filter(o -> o.getId().equals(answer.getOptionId()))
                    .findFirst()
                    .orElseThrow(() -> new AppException(ErrorCode.SURVEY_INVALID_QUESTIONS, "Lựa chọn không thuộc câu hỏi " + answer.getQuestionId()));
            scoredAnswers.add(SurveyAnswerItemDto.builder()
                    .questionId(question.getId()).optionId(option.getId()).score(option.getScore()).build());
        }

        boolean hasMissingRequired = questions.stream()
                .filter(q -> Boolean.TRUE.equals(q.getIsRequired()))
                .anyMatch(q -> !answeredQuestionIds.contains(q.getId()));

        SurveyResultStatus status;
        Double totalScore = null;

        if (hasMissingRequired) {
            status = SurveyResultStatus.INCOMPLETE;
        } else {
            status = SurveyResultStatus.COMPLETE;
            int sum = scoredAnswers.stream()
                    .mapToInt(SurveyAnswerItemDto::getScore)
                    .sum();
            totalScore = (double) sum;
        }

        String responsesJson;
        try {
            responsesJson = objectMapper.writeValueAsString(scoredAnswers);
        } catch (JsonProcessingException e) {
            throw new AppException(ErrorCode.SURVEY_INVALID_QUESTIONS);
        }

        SurveyResult result = SurveyResult.builder()
                .student(student)
                .survey(survey)
                .score(totalScore)
                .responsesJson(responsesJson)
                .status(status)
                .build();

        SurveyResult saved = surveyResultRepository.save(result);
        systemLogService.log(studentUser, ACTION_SUBMIT, TARGET_RESULT_ENTITY, saved.getResultId(), LogResult.SUCCESS,
                "Sinh viên nộp phiếu khảo sát: " + survey.getTitle() + ", điểm=" + totalScore + ", status=" + status);

        return toResultResponse(saved, survey, student, scoringRules);
    }

    @Override
    @Transactional(readOnly = true)
    public SurveyResultResponse getMyLatestResult(User studentUser) {
        if (studentUser.getRole() != UserRole.STUDENT) {
            throw new AppException(ErrorCode.STUDENT_ONLY);
        }
        SurveyResult result = surveyResultRepository.findFirstByStudent_StudentIdAndDeletedAtIsNullOrderByCreatedAtDesc(studentUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.SURVEY_RESULT_NOT_FOUND));

        return toResultResponse(result);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SurveyResultResponse> getMyResultsHistory(User studentUser) {
        if (studentUser.getRole() != UserRole.STUDENT) {
            throw new AppException(ErrorCode.STUDENT_ONLY);
        }
        return surveyResultRepository.findByStudent_StudentIdAndDeletedAtIsNullOrderByCreatedAtDesc(studentUser.getUserId()).stream()
                .map(this::toResultResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SurveyResultResponse> listAllResultsForStaff(
            User staffUser,
            Integer surveyId,
            SurveyResultStatus status,
            String keyword) {
        if (staffUser.getRole() != UserRole.COUNSELOR) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        String normalizedKeyword = (keyword != null && !keyword.isBlank())
                ? keyword.trim().toLowerCase(Locale.ROOT)
                : null;

        // Chỉ sinh viên có hồ sơ hỗ trợ được phân công cho chuyên viên này (B13)
        Set<Integer> assignedStudentIds = supportProfileRepository.findStudentIdsByCounselorId(staffUser.getUserId());

        return surveyResultRepository.findAllActiveWithStudentAndSurveyOrderByCreatedAtDesc().stream()
                .filter(r -> r.getStudent() != null && assignedStudentIds.contains(r.getStudent().getStudentId()))
                .filter(r -> surveyId == null || (r.getSurvey() != null && surveyId.equals(r.getSurvey().getSurveyId())))
                .filter(r -> status == null || r.getStatus() == status)
                .filter(r -> matchesResultKeyword(r, normalizedKeyword))
                .map(this::toResultResponse)
                .toList();
    }

    private boolean matchesResultKeyword(SurveyResult result, String normalizedKeyword) {
        if (normalizedKeyword == null) {
            return true;
        }
        String studentCode = result.getStudent() != null && result.getStudent().getStudentCode() != null
                ? result.getStudent().getStudentCode().toLowerCase(Locale.ROOT)
                : "";
        String studentName = result.getStudent() != null && result.getStudent().getFullName() != null
                ? result.getStudent().getFullName().toLowerCase(Locale.ROOT)
                : "";
        String surveyTitle = result.getSurvey() != null && result.getSurvey().getTitle() != null
                ? result.getSurvey().getTitle().toLowerCase(Locale.ROOT)
                : "";
        return studentCode.contains(normalizedKeyword)
                || studentName.contains(normalizedKeyword)
                || surveyTitle.contains(normalizedKeyword);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SurveyResultResponse> getStudentResultsForCounselor(User staffUser, Integer studentId) {
        if (staffUser.getRole() != UserRole.COUNSELOR) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        ensureAssignedCounselor(staffUser, studentId);
        return surveyResultRepository.findByStudent_StudentIdAndDeletedAtIsNullOrderByCreatedAtDesc(studentId).stream()
                .map(this::toResultResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public SurveyResultResponse getResultDetail(User user, Integer resultId) {
        SurveyResult result = surveyResultRepository.findByResultIdAndDeletedAtIsNull(resultId)
                .orElseThrow(() -> new AppException(ErrorCode.SURVEY_RESULT_NOT_FOUND));

        // Lớp bảo vệ thứ hai sau @PreAuthorize: chỉ sinh viên chủ phiếu hoặc chuyên viên
        boolean ownStudent = user.getRole() == UserRole.STUDENT && result.getStudent().getStudentId().equals(user.getUserId());
        if (!ownStudent && user.getRole() != UserRole.COUNSELOR) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        if (!ownStudent) {
            ensureAssignedCounselor(user, result.getStudent().getStudentId());
        }

        return toResultResponse(result);
    }

    private void ensureAssignedCounselor(User counselorUser, Integer studentId) {
        if (!supportProfileRepository.existsByStudentStudentIdAndAssignedCounselorCounselorId(studentId, counselorUser.getUserId())) {
            systemLogService.log(counselorUser, "SURVEY_RESULT_VIEW", "Students", studentId, LogResult.DENIED,
                    "Chuyên viên không được phân công hồ sơ của sinh viên");
            throw new AppException(ErrorCode.SURVEY_RESULT_ACCESS_DENIED);
        }
    }

    // =========================================================================
    // HỖ TRỢ CHUYỂN ĐỔI ENTITY -> DTO
    // =========================================================================

    private SurveyResponse toResponse(Survey survey) {
        List<SurveyQuestionDto> questions = parseQuestions(survey.getQuestions());
        ScoringRulesDto scoringRules = parseScoringRules(survey.getScoringRules());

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

    private SurveyResultResponse toResultResponse(SurveyResult result) {
        return toResultResponse(result, result.getSurvey(), result.getStudent(), parseScoringRules(result.getSurvey().getScoringRules()));
    }

    private SurveyResultResponse toResultResponse(SurveyResult result, Survey survey, Student student, ScoringRulesDto scoringRules) {
        List<SurveyAnswerItemDto> answers = Collections.emptyList();
        try {
            if (result.getResponsesJson() != null) {
                answers = objectMapper.readValue(result.getResponsesJson(), new TypeReference<>() {});
            }
        } catch (JsonProcessingException e) {
            log.warn("Lỗi đọc JSON câu trả lời của kết quả ID {}: {}", result.getResultId(), e.getMessage());
        }

        String level = "Chưa xác định";
        String levelDescription = "Phiếu khảo sát chưa đủ dữ liệu tính điểm.";
        String recommendation = null;
        Integer maxScore = scoringRules != null ? scoringRules.getMaxScore() : null;

        if (result.getScore() != null && scoringRules != null && scoringRules.getThresholds() != null) {
            int scoreInt = result.getScore().intValue();
            for (ScoreThresholdDto threshold : scoringRules.getThresholds()) {
                if (scoreInt >= threshold.getMinScore() && scoreInt <= threshold.getMaxScore()) {
                    level = threshold.getLevel();
                    levelDescription = threshold.getDescription();
                    recommendation = threshold.getRecommendation();
                    break;
                }
            }
        }

        return SurveyResultResponse.builder()
                .resultId(result.getResultId())
                .surveyId(survey.getSurveyId())
                .surveyTitle(survey.getTitle())
                .surveyVersion(survey.getVersion())
                .studentId(student.getStudentId())
                .studentName(student.getFullName())
                .studentCode(student.getStudentCode())
                .score(result.getScore())
                .maxScore(maxScore)
                .level(level)
                .levelDescription(levelDescription)
                .recommendation(recommendation)
                .responses(answers)
                .status(result.getStatus())
                .disclaimer(DISCLAIMER_TEXT)
                .createdAt(result.getCreatedAt())
                .build();
    }

    private List<SurveyQuestionDto> parseQuestions(String json) {
        if (json == null) return Collections.emptyList();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (JsonProcessingException e) {
            log.warn("Lỗi parse câu hỏi JSON: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private ScoringRulesDto parseScoringRules(String json) {
        if (json == null) return null;
        try {
            ScoringRulesDto rules = objectMapper.readValue(json, ScoringRulesDto.class);
            if (rules != null && rules.getThresholds() != null) {
                for (ScoreThresholdDto threshold : rules.getThresholds()) {
                    threshold.setLevel(sanitizeLegacySampleLabel(threshold.getLevel()));
                    threshold.setDescription(sanitizeLegacySampleLabel(threshold.getDescription()));
                }
            }
            return rules;
        } catch (JsonProcessingException e) {
            log.warn("Lỗi parse quy tắc tính điểm JSON: {}", e.getMessage());
            return null;
        }
    }

    private static String sanitizeLegacySampleLabel(String value) {
        if (value == null) return null;
        return LEGACY_SAMPLE_SUFFIX_PATTERN.matcher(value).replaceAll("").trim();
    }
}
