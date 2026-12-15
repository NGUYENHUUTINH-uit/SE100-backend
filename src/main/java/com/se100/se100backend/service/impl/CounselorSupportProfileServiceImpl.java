package com.se100.se100backend.service.impl;


import com.se100.se100backend.config.TimeConfig;import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.se100.se100backend.dto.supportprofile.CounselorProfileDetailResponse;
import com.se100.se100backend.dto.supportprofile.CounselorProfileListItemResponse;
import com.se100.se100backend.dto.supportprofile.CreateSupportProfileRequest;
import com.se100.se100backend.dto.supportprofile.UpdateSupportProfileStatusRequest;
import com.se100.se100backend.dto.supportprofile.UpdateSupportProfileSummaryRequest;
import com.se100.se100backend.dto.survey.ScoreThresholdDto;
import com.se100.se100backend.dto.survey.ScoringRulesDto;
import com.se100.se100backend.entity.Appointment;
import com.se100.se100backend.entity.CounselingSession;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.ProfileAssignment;
import com.se100.se100backend.entity.SessionNoteVersion;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.SupportPlan;
import com.se100.se100backend.entity.SupportProfile;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.Survey;
import com.se100.se100backend.entity.SurveyResult;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.ProfileStatus;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.SurveyResultStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.AppointmentRepository;
import com.se100.se100backend.repository.CounselingSessionRepository;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.ProfileAssignmentRepository;
import com.se100.se100backend.repository.SessionNoteVersionRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.SupportPlanRepository;
import com.se100.se100backend.repository.SupportProfileRepository;
import com.se100.se100backend.repository.SupportRequestRepository;
import com.se100.se100backend.repository.SurveyResultRepository;
import com.se100.se100backend.service.CounselorSupportProfileService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class CounselorSupportProfileServiceImpl implements CounselorSupportProfileService {

    private static final Pattern DIACRITICS_PATTERN = Pattern.compile("\\p{M}+");
    private static final String TARGET_ENTITY = "SupportProfile";
    private static final String ACTION_CREATE_PROFILE = "CREATE_SUPPORT_PROFILE";
    private static final String ACTION_UPDATE_SUMMARY = "UPDATE_PROFILE_SUMMARY";
    private static final String ACTION_UPDATE_STATUS = "UPDATE_PROFILE_STATUS";

    private final SupportProfileRepository supportProfileRepository;
    private final CounselorRepository counselorRepository;
    private final StudentRepository studentRepository;
    private final SupportPlanRepository supportPlanRepository;
    private final ProfileAssignmentRepository profileAssignmentRepository;
    private final CounselingSessionRepository counselingSessionRepository;
    private final SessionNoteVersionRepository sessionNoteVersionRepository;
    private final AppointmentRepository appointmentRepository;
    private final SupportRequestRepository supportRequestRepository;
    private final SurveyResultRepository surveyResultRepository;
    private final SystemLogService systemLogService;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional(readOnly = true)
    public List<CounselorProfileListItemResponse> listProfiles(User counselorUser, ProfileStatus status, String keyword) {
        Counselor counselor = requireCounselor(counselorUser);
        List<SupportProfile> profiles = status != null
                ? supportProfileRepository.findAllByCounselorIdAndStatusWithDetails(counselor.getCounselorId(), status)
                : supportProfileRepository.findAllByCounselorIdWithDetails(counselor.getCounselorId());

        String foldedKeyword = foldVietnamese(keyword);

        return profiles.stream()
                .filter(p -> matchesKeyword(p, foldedKeyword))
                .map(this::toListItemResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CounselorProfileDetailResponse getProfileDetail(User counselorUser, Integer profileId) {
        Counselor counselor = requireCounselor(counselorUser);
        SupportProfile profile = supportProfileRepository.findByIdWithDetails(profileId)
                .orElseThrow(() -> new AppException(ErrorCode.PROFILE_NOT_FOUND));

        validateOwnership(counselor, profile);

        return toDetailResponse(profile);
    }

    @Override
    @Transactional
    public CounselorProfileDetailResponse createProfile(User counselorUser, CreateSupportProfileRequest request) {
        Counselor counselor = requireCounselor(counselorUser);
        Student student = studentRepository.findById(request.getStudentId())
                .orElseThrow(() -> new AppException(ErrorCode.STUDENT_NOT_FOUND));

        Optional<SupportProfile> active = supportProfileRepository.findFirstActiveByStudentId(student.getStudentId());
        if (active.isPresent()) {
            SupportProfile existing = active.get();
            boolean mine = existing.getAssignedCounselor().getCounselorId().equals(counselor.getCounselorId());
            if (!mine || request.getLinkRequestId() == null) {
                throw new AppException(ErrorCode.STUDENT_PROFILE_ALREADY_EXISTS,
                        "Sinh viên đã có hồ sơ hỗ trợ đang hoạt động do " + existing.getAssignedCounselor().getFullName() + " phụ trách");
            }
            // B2: sinh viên đã có hồ sơ của chính chuyên viên này -> gắn yêu cầu vào hồ sơ đó thay vì báo lỗi
            linkRequest(request.getLinkRequestId(), student, existing);
            systemLogService.log(counselorUser, ACTION_CREATE_PROFILE, TARGET_ENTITY, existing.getProfileId(), LogResult.SUCCESS,
                    "Gắn yêu cầu " + request.getLinkRequestId() + " vào hồ sơ đang hoạt động của sinh viên " + student.getStudentCode());
            return toDetailResponse(existing);
        }

        SupportProfile profile = SupportProfile.builder()
                .student(student)
                .assignedCounselor(counselor)
                .receivedDate(LocalDate.now(TimeConfig.DEFAULT_ZONE))
                .status(ProfileStatus.IN_PROGRESS)
                .summary(request.getSummary())
                .build();

        SupportProfile saved = supportProfileRepository.save(profile);

        if (request.getLinkRequestId() != null) {
            linkRequest(request.getLinkRequestId(), student, saved);
        }

        systemLogService.log(
                counselorUser,
                ACTION_CREATE_PROFILE,
                TARGET_ENTITY,
                saved.getProfileId(),
                LogResult.SUCCESS,
                "Tạo hồ sơ hỗ trợ cho sinh viên " + student.getStudentCode()
        );

        return toDetailResponse(saved);
    }

    @Override
    @Transactional
    public CounselorProfileDetailResponse updateSummary(User counselorUser, Integer profileId, UpdateSupportProfileSummaryRequest request) {
        Counselor counselor = requireCounselor(counselorUser);
        SupportProfile profile = supportProfileRepository.findByIdWithDetails(profileId)
                .orElseThrow(() -> new AppException(ErrorCode.PROFILE_NOT_FOUND));

        validateOwnership(counselor, profile);

        profile.setSummary(request.getSummary());
        profile.setUpdatedAt(LocalDateTime.now(TimeConfig.DEFAULT_ZONE));
        SupportProfile updated = supportProfileRepository.save(profile);

        systemLogService.log(
                counselorUser,
                ACTION_UPDATE_SUMMARY,
                TARGET_ENTITY,
                updated.getProfileId(),
                LogResult.SUCCESS,
                "Cập nhật tóm tắt quá trình hỗ trợ"
        );

        return toDetailResponse(updated);
    }

    @Override
    @Transactional
    public CounselorProfileDetailResponse updateStatus(User counselorUser, Integer profileId, UpdateSupportProfileStatusRequest request) {
        Counselor counselor = requireCounselor(counselorUser);
        SupportProfile profile = supportProfileRepository.findByIdWithDetails(profileId)
                .orElseThrow(() -> new AppException(ErrorCode.PROFILE_NOT_FOUND));

        validateOwnership(counselor, profile);

        profile.setStatus(request.getStatus());
        if (request.getSummary() != null && !request.getSummary().isBlank()) {
            profile.setSummary(request.getSummary());
        }
        profile.setUpdatedAt(LocalDateTime.now(TimeConfig.DEFAULT_ZONE));
        SupportProfile updated = supportProfileRepository.save(profile);

        systemLogService.log(
                counselorUser,
                ACTION_UPDATE_STATUS,
                TARGET_ENTITY,
                updated.getProfileId(),
                LogResult.SUCCESS,
                "Cập nhật trạng thái hồ sơ sang " + request.getStatus()
        );

        return toDetailResponse(updated);
    }

    // ---------- Helper Methods ----------

    private Counselor requireCounselor(User counselorUser) {
        return counselorRepository.findById(counselorUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.COUNSELOR_NOT_FOUND));
    }

    private void linkRequest(Integer requestId, Student student, SupportProfile profile) {
        supportRequestRepository.findById(requestId).ifPresent(req -> {
            if (req.getStudent().getStudentId().equals(student.getStudentId())) {
                req.setProfile(profile);
                supportRequestRepository.save(req);
            }
        });
    }

    private void validateOwnership(Counselor counselor, SupportProfile profile) {
        if (!counselor.getCounselorId().equals(profile.getAssignedCounselor().getCounselorId())) {
            throw new AppException(ErrorCode.PROFILE_ACCESS_DENIED);
        }
    }

    private boolean matchesKeyword(SupportProfile p, String foldedKeyword) {
        if (foldedKeyword.isEmpty()) {
            return true;
        }
        Student s = p.getStudent();
        String target = String.format("%s %s %s %s %s",
                s.getStudentCode(),
                s.getFullName(),
                s.getFaculty() != null ? s.getFaculty() : "",
                s.getMajor() != null ? s.getMajor() : "",
                p.getSummary() != null ? p.getSummary() : ""
        );
        return foldVietnamese(target).contains(foldedKeyword);
    }

    private String foldVietnamese(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String normalized = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD);
        return DIACRITICS_PATTERN.matcher(normalized)
                .replaceAll("")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT);
    }

    private CounselorProfileListItemResponse toListItemResponse(SupportProfile p) {
        Student s = p.getStudent();

        Optional<SupportPlan> latestPlan = supportPlanRepository.findLatestByProfileId(p.getProfileId());
        LocalDate nextFollowUpDate = latestPlan.map(SupportPlan::getNextFollowUpDate).orElse(null);

        List<CounselingSession> sessions = counselingSessionRepository.findAllByProfileIdWithDetails(p.getProfileId());
        LocalDateTime lastSupportAt = sessions.isEmpty() ? null : sessions.get(0).getSessionTime();

        List<Appointment> appointments = appointmentRepository.findAllByProfileIdOrderByStartTimeDesc(p.getProfileId());
        boolean hasNoShow = appointments.stream().anyMatch(a -> a.getStatus() == AppointmentStatus.NO_SHOW);

        List<SupportRequest> requests = supportRequestRepository.findAllByProfileIdOrStudentIdWithDetails(p.getProfileId(), s.getStudentId());
        boolean hasNeedRecontact = requests.stream().anyMatch(r -> r.getStatus() == RequestStatus.NEED_RECONTACT);

        return CounselorProfileListItemResponse.builder()
                .profileId(p.getProfileId())
                .studentId(s.getStudentId())
                .studentCode(s.getStudentCode())
                .fullName(s.getFullName())
                .faculty(s.getFaculty())
                .major(s.getMajor())
                .email(s.getEmail())
                .phoneNumber(s.getPhoneNumber())
                .status(p.getStatus())
                .receivedDate(p.getReceivedDate())
                .summary(p.getSummary())
                .lastSupportAt(lastSupportAt)
                .nextFollowUpDate(nextFollowUpDate)
                .needsRecontact(hasNoShow || hasNeedRecontact)
                .updatedAt(p.getUpdatedAt() != null ? p.getUpdatedAt() : p.getCreatedAt())
                .build();
    }

    private CounselorProfileDetailResponse toDetailResponse(SupportProfile p) {
        Student s = p.getStudent();
        Counselor c = p.getAssignedCounselor();

        // 1. Student Summary
        CounselorProfileDetailResponse.StudentSummaryDto studentDto = CounselorProfileDetailResponse.StudentSummaryDto.builder()
                .studentId(s.getStudentId())
                .studentCode(s.getStudentCode())
                .fullName(s.getFullName())
                .faculty(s.getFaculty())
                .major(s.getMajor())
                .email(s.getEmail())
                .phoneNumber(s.getPhoneNumber())
                .isPhoneVerified(s.getIsPhoneVerified())
                .build();

        // 2. Assigned Counselor
        CounselorProfileDetailResponse.CounselorSummaryDto counselorDto = CounselorProfileDetailResponse.CounselorSummaryDto.builder()
                .counselorId(c.getCounselorId())
                .fullName(c.getFullName())
                .specialization(c.getSpecialization())
                .internalPhone(c.getInternalPhone())
                .build();

        // 3. Latest Plan
        Optional<SupportPlan> latestPlanOpt = supportPlanRepository.findLatestByProfileId(p.getProfileId());
        CounselorProfileDetailResponse.LatestPlanDto latestPlanDto = latestPlanOpt.map(plan ->
                CounselorProfileDetailResponse.LatestPlanDto.builder()
                        .planId(plan.getPlanId())
                        .version(plan.getVersion())
                        .plan(plan.getPlan())
                        .nextFollowUpDate(plan.getNextFollowUpDate())
                        .referralResult(plan.getReferralResult())
                        .editor(CounselorProfileDetailResponse.CounselorSummaryDto.builder()
                                .counselorId(plan.getUpdatedBy().getCounselorId())
                                .fullName(plan.getUpdatedBy().getFullName())
                                .build())
                        .updatedAt(plan.getUpdatedAt())
                        .build()
        ).orElse(null);

        // 4. Requests
        List<SupportRequest> requests = supportRequestRepository.findAllByProfileIdOrStudentIdWithDetails(p.getProfileId(), s.getStudentId());
        List<CounselorProfileDetailResponse.ProfileRequestDto> requestDtos = requests.stream()
                .map(r -> CounselorProfileDetailResponse.ProfileRequestDto.builder()
                        .requestId(r.getRequestId())
                        .requestCode(r.getRequestCode())
                        .source(r.getSource())
                        .severityLevel(r.getSeverityLevel())
                        .status(r.getStatus())
                        .issueGroup(r.getIssueGroup() != null ? r.getIssueGroup().name() : null)
                        .description(r.getDescription())
                        .createdAt(r.getCreatedAt())
                        .build()
                ).toList();

        // 5. Sessions & latest note versions
        List<CounselingSession> sessions = counselingSessionRepository.findAllByProfileIdWithDetails(p.getProfileId());
        List<Integer> sessionIds = sessions.stream().map(CounselingSession::getSessionId).toList();
        Map<Integer, SessionNoteVersion> latestNotes = new HashMap<>();
        if (!sessionIds.isEmpty()) {
            List<SessionNoteVersion> allNotes = sessionNoteVersionRepository.findAllBySessionIdsWithDetails(sessionIds);
            for (SessionNoteVersion note : allNotes) {
                latestNotes.putIfAbsent(note.getSession().getSessionId(), note);
            }
        }

        List<CounselorProfileDetailResponse.ProfileSessionDto> sessionDtos = sessions.stream()
                .map(cs -> {
                    SessionNoteVersion note = latestNotes.get(cs.getSessionId());
                    return CounselorProfileDetailResponse.ProfileSessionDto.builder()
                            .sessionId(cs.getSessionId())
                            .appointmentId(cs.getAppointment() != null ? cs.getAppointment().getAppointmentId() : null)
                            .sessionTime(cs.getSessionTime())
                            .editor(CounselorProfileDetailResponse.CounselorSummaryDto.builder()
                                    .counselorId(cs.getCreatedBy().getCounselorId())
                                    .fullName(cs.getCreatedBy().getFullName())
                                    .build())
                            .sharedInstructions(note != null ? note.getSharedInstructions() : null)
                            .nextAppointmentDate(note != null ? note.getNextAppointmentDate() : null)
                            .build();
                }).toList();

        // 6. Appointments
        List<Appointment> appointments = appointmentRepository.findAllByProfileIdOrderByStartTimeDesc(p.getProfileId());
        List<CounselorProfileDetailResponse.ProfileAppointmentDto> appointmentDtos = appointments.stream()
                .map(a -> {
                    Integer sessionId = (a.getSession() != null && a.getSession().getDeletedAt() == null)
                            ? a.getSession().getSessionId() : null;
                    return CounselorProfileDetailResponse.ProfileAppointmentDto.builder()
                            .appointmentId(a.getAppointmentId())
                            .startTime(a.getStartTime())
                            .endTime(a.getEndTime())
                            .status(a.getStatus())
                            .needsSessionNote(CounselorAppointmentServiceImpl.computeNeedsSessionNote(a, sessionId))
                            .build();
                }).toList();

        // 7. Survey Results
        List<SurveyResult> surveyResults = surveyResultRepository.findAllActiveByStudentIdsWithSurveyOrderByCreatedAtDesc(List.of(s.getStudentId()));
        List<CounselorProfileDetailResponse.ProfileSurveyResultDto> surveyDtos = surveyResults.stream()
                .map(this::toProfileSurveyResultDto)
                .toList();

        // 8. Assignments
        List<ProfileAssignment> assignments = profileAssignmentRepository.findAllByProfileIdWithCounselors(p.getProfileId());
        List<CounselorProfileDetailResponse.ProfileAssignmentDto> assignmentDtos = assignments.stream()
                .map(pa -> CounselorProfileDetailResponse.ProfileAssignmentDto.builder()
                        .assignmentId(pa.getAssignmentId())
                        .from(pa.getFromCounselor() != null ? CounselorProfileDetailResponse.CounselorSummaryDto.builder()
                                .counselorId(pa.getFromCounselor().getCounselorId())
                                .fullName(pa.getFromCounselor().getFullName())
                                .build() : null)
                        .to(CounselorProfileDetailResponse.CounselorSummaryDto.builder()
                                .counselorId(pa.getToCounselor().getCounselorId())
                                .fullName(pa.getToCounselor().getFullName())
                                .build())
                        .assignedAt(pa.getAssignedAt())
                        .build()
                ).toList();

        return CounselorProfileDetailResponse.builder()
                .profileId(p.getProfileId())
                .student(studentDto)
                .assignedCounselor(counselorDto)
                .receivedDate(p.getReceivedDate())
                .status(p.getStatus())
                .summary(p.getSummary())
                .latestPlan(latestPlanDto)
                .requests(requestDtos)
                .sessions(sessionDtos)
                .appointments(appointmentDtos)
                .surveyResults(surveyDtos)
                .assignments(assignmentDtos)
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .build();
    }

    private CounselorProfileDetailResponse.ProfileSurveyResultDto toProfileSurveyResultDto(SurveyResult sr) {
        Survey survey = sr.getSurvey();
        ScoringRulesDto scoringRules = parseScoringRules(survey != null ? survey.getScoringRules() : null);
        Integer maxScore = scoringRules != null ? scoringRules.getMaxScore() : null;
        String bandLabel = null;

        if (sr.getStatus() == SurveyResultStatus.COMPLETE
                && sr.getScore() != null
                && scoringRules != null
                && scoringRules.getThresholds() != null) {
            int scoreInt = sr.getScore().intValue();
            for (ScoreThresholdDto threshold : scoringRules.getThresholds()) {
                if (scoreInt >= threshold.getMinScore() && scoreInt <= threshold.getMaxScore()) {
                    bandLabel = threshold.getLevel();
                    break;
                }
            }
        }

        return CounselorProfileDetailResponse.ProfileSurveyResultDto.builder()
                .resultId(sr.getResultId())
                .surveyId(survey != null ? survey.getSurveyId() : null)
                .surveyTitle(survey != null ? survey.getTitle() : null)
                .surveyVersion(survey != null ? survey.getVersion() : null)
                .score(sr.getScore())
                .maxScore(maxScore)
                .bandLabel(bandLabel)
                .status(sr.getStatus())
                .createdAt(sr.getCreatedAt())
                .build();
    }

    private ScoringRulesDto parseScoringRules(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, ScoringRulesDto.class);
        } catch (JsonProcessingException e) {
            log.warn("Lỗi phân tích quy tắc tính điểm khảo sát: {}", e.getMessage());
            return null;
        }
    }
}
