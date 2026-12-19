package com.se100.se100backend.service.impl;


import com.se100.se100backend.config.TimeConfig;import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.se100.se100backend.dto.appointment.CounselorAppointmentResponse;
import com.se100.se100backend.dto.support.CloseSupportRequestDto;
import com.se100.se100backend.dto.support.CounselorSupportRequestResponse;
import com.se100.se100backend.dto.support.ScheduleFromRequestDto;
import com.se100.se100backend.dto.survey.ScoreThresholdDto;
import com.se100.se100backend.dto.survey.ScoringRulesDto;
import com.se100.se100backend.entity.Appointment;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.CounselorAvailability;
import com.se100.se100backend.entity.RequestAction;
import com.se100.se100backend.entity.SupportProfile;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.Survey;
import com.se100.se100backend.entity.SurveyResult;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.IssueGroup;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.ProfileStatus;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.SurveyResultStatus;
import com.se100.se100backend.event.AppointmentStatusChangedEvent;
import com.se100.se100backend.event.SupportRequestUpdatedEvent;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.AppointmentRepository;
import com.se100.se100backend.repository.CounselorAvailabilityRepository;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.RequestActionRepository;
import com.se100.se100backend.repository.SupportProfileRepository;
import com.se100.se100backend.repository.SupportRequestRepository;
import com.se100.se100backend.repository.SurveyResultRepository;
import com.se100.se100backend.service.CounselorSupportRequestService;
import com.se100.se100backend.service.SystemLogService;
import com.se100.se100backend.service.UserAvatarService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class CounselorSupportRequestServiceImpl implements CounselorSupportRequestService {

    private static final Pattern DIACRITICS_PATTERN = Pattern.compile("\\p{M}+");
    private static final DateTimeFormatter TIME_DATE_FMT = DateTimeFormatter.ofPattern("HH:mm 'ngày' dd/MM/yyyy");
    private static final String ACTION_ACKNOWLEDGED = "ACKNOWLEDGED";
    private static final String ACTION_CLOSED = "CLOSED";
    private static final String ACTION_SCHEDULED = "SCHEDULED";
    private static final String LOG_ACTION_ACKNOWLEDGE = "ACKNOWLEDGE_SUPPORT_REQUEST";
    private static final String LOG_ACTION_CLOSE = "CLOSE_SUPPORT_REQUEST";
    private static final String LOG_ACTION_SCHEDULE = "SCHEDULE_FROM_SUPPORT_REQUEST";
    private static final String TARGET_ENTITY = "SupportRequest";

    private final SupportRequestRepository supportRequestRepository;
    private final CounselorRepository counselorRepository;
    private final SupportProfileRepository supportProfileRepository;
    private final SurveyResultRepository surveyResultRepository;
    private final RequestActionRepository requestActionRepository;
    private final CounselorAvailabilityRepository counselorAvailabilityRepository;
    private final AppointmentRepository appointmentRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final SystemLogService systemLogService;
    private final ObjectMapper objectMapper;
    private UserAvatarService userAvatarService;

    @Autowired(required = false)
    public void setUserAvatarService(UserAvatarService userAvatarService) {
        this.userAvatarService = userAvatarService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CounselorSupportRequestResponse> listSupportRequests(
            User counselorUser,
            RequestStatus status,
            IssueGroup issueGroup,
            String assignedScope,
            String keyword
    ) {
        Counselor counselor = requireCounselor(counselorUser);
        String scope = normalizeAssignedScope(assignedScope);
        String foldedKeyword = foldVietnamese(keyword);

        List<SupportRequest> filtered = supportRequestRepository
                .findAllActiveBySourceWithDetails(RequestSource.NORMAL)
                .stream()
                .filter(r -> status == null || r.getStatus() == status)
                .filter(r -> issueGroup == null || r.getIssueGroup() == issueGroup)
                .filter(r -> matchesScope(r, scope, counselor.getCounselorId()))
                .filter(r -> matchesKeyword(r, foldedKeyword))
                .toList();

        if (filtered.isEmpty()) {
            return List.of();
        }

        Set<Integer> studentIds = filtered.stream()
                .map(r -> r.getStudent().getStudentId())
                .collect(Collectors.toSet());

        Map<Integer, SurveyResult> latestSurveyByStudent = new HashMap<>();
        if (!studentIds.isEmpty()) {
            for (SurveyResult sr : surveyResultRepository.findAllActiveByStudentIdsWithSurveyOrderByCreatedAtDesc(studentIds)) {
                latestSurveyByStudent.putIfAbsent(sr.getStudent().getStudentId(), sr);
            }
        }

        Map<Integer, String> avatars = userAvatarService != null
                ? userAvatarService.resolveAvatarUrls(studentIds)
                : Map.of();

        return filtered.stream()
                .map(r -> CounselorSupportRequestResponse.from(
                        r, toLatestSurveySummary(latestSurveyByStudent.get(r.getStudent().getStudentId()))))
                .peek(dto -> {
                    if (dto.getStudent() != null) {
                        dto.getStudent().setAvatarUrl(avatars.get(dto.getStudent().getStudentId()));
                    }
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CounselorSupportRequestResponse getSupportRequestDetail(User counselorUser, Integer requestId) {
        requireCounselor(counselorUser);

        SupportRequest request = supportRequestRepository
                .findActiveByIdAndSourceWithDetails(requestId, RequestSource.NORMAL)
                .orElseThrow(() -> new AppException(ErrorCode.REQUEST_NOT_FOUND));

        SurveyResult latestSurvey = surveyResultRepository
                .findFirstByStudent_StudentIdAndDeletedAtIsNullOrderByCreatedAtDesc(request.getStudent().getStudentId())
                .orElse(null);

        return toResponse(request, latestSurvey);
    }

    @Override
    @Transactional
    public CounselorSupportRequestResponse acknowledgeRequest(User counselorUser, Integer requestId) {
        Counselor counselor = requireCounselor(counselorUser);

        SupportRequest request = supportRequestRepository.findByIdForUpdate(requestId)
                .filter(r -> r.getSource() == RequestSource.NORMAL)
                .orElseThrow(() -> new AppException(ErrorCode.REQUEST_NOT_FOUND));

        if (request.getStatus() == RequestStatus.CLOSED) {
            systemLogService.log(
                    counselorUser,
                    LOG_ACTION_ACKNOWLEDGE,
                    TARGET_ENTITY,
                    requestId,
                    LogResult.DENIED,
                    ErrorCode.EVENT_ALREADY_CLOSED.getMessage()
            );
            throw new AppException(ErrorCode.EVENT_ALREADY_CLOSED);
        }

        if (request.getAssignedTo() != null
                || request.getAcknowledgedAt() != null
                || request.getStatus() == RequestStatus.ACKNOWLEDGED
                || request.getStatus() == RequestStatus.IN_PROGRESS) {
            String conflictMessage = buildAlreadyAcknowledgedMessage(counselor, request);
            systemLogService.log(
                    counselorUser,
                    LOG_ACTION_ACKNOWLEDGE,
                    TARGET_ENTITY,
                    requestId,
                    LogResult.DENIED,
                    conflictMessage
            );
            throw new AppException(ErrorCode.REQUEST_ALREADY_ACKNOWLEDGED, conflictMessage);
        }

        if (request.getStatus() != RequestStatus.PENDING) {
            systemLogService.log(
                    counselorUser,
                    LOG_ACTION_ACKNOWLEDGE,
                    TARGET_ENTITY,
                    requestId,
                    LogResult.DENIED,
                    ErrorCode.REQUEST_STATUS_INVALID_FOR_ACKNOWLEDGE.getMessage()
            );
            throw new AppException(ErrorCode.REQUEST_STATUS_INVALID_FOR_ACKNOWLEDGE);
        }

        // Lưu ý ràng buộc CSDL ck_req_severity_audit: giữ severityLevel là null cho tới khi chuyên viên phân loại mức độ.
        request.setStatus(RequestStatus.ACKNOWLEDGED);
        request.setAssignedTo(counselor);
        request.setAcknowledgedAt(LocalDateTime.now(TimeConfig.DEFAULT_ZONE));
        // B2: sinh viên đã có hồ sơ đang hoạt động do chính chuyên viên này phụ trách -> gắn yêu cầu vào luôn
        if (request.getProfile() == null) {
            supportProfileRepository.findFirstActiveByStudentId(request.getStudent().getStudentId())
                    .filter(p -> p.getAssignedCounselor().getCounselorId().equals(counselor.getCounselorId()))
                    .ifPresent(request::setProfile);
        }

        SupportRequest saved = supportRequestRepository.saveAndFlush(request);

        requestActionRepository.save(RequestAction.builder()
                .request(saved)
                .actionType(ACTION_ACKNOWLEDGED)
                .note("Chuyên viên " + counselor.getFullName() + " tự tiếp nhận yêu cầu từ danh sách chung")
                .performedBy(counselor)
                .build());

        systemLogService.log(
                counselorUser,
                LOG_ACTION_ACKNOWLEDGE,
                TARGET_ENTITY,
                saved.getRequestId(),
                LogResult.SUCCESS,
                "Tiếp nhận yêu cầu " + saved.getRequestCode() + " (assignedTo=" + counselor.getCounselorId() + ")"
        );

        log.info("Chuyên viên counselorId={} đã tiếp nhận yêu cầu hỗ trợ requestId={}, requestCode={}",
                counselor.getCounselorId(), saved.getRequestId(), saved.getRequestCode());

        eventPublisher.publishEvent(new SupportRequestUpdatedEvent(
                saved.getRequestId(),
                saved.getRequestCode(),
                saved.getStudent().getStudentId(),
                SupportRequestUpdatedEvent.Action.ACKNOWLEDGED,
                counselor.getFullName(),
                null
        ));

        SurveyResult latestSurvey = surveyResultRepository
                .findFirstByStudent_StudentIdAndDeletedAtIsNullOrderByCreatedAtDesc(saved.getStudent().getStudentId())
                .orElse(null);

        return toResponse(saved, latestSurvey);
    }

    @Override
    @Transactional
    public CounselorSupportRequestResponse closeRequest(User counselorUser, Integer requestId, CloseSupportRequestDto dto) {
        Counselor counselor = requireCounselor(counselorUser);
        SupportRequest request = supportRequestRepository.findByIdForUpdate(requestId)
                .filter(r -> r.getSource() == RequestSource.NORMAL)
                .orElseThrow(() -> new AppException(ErrorCode.REQUEST_NOT_FOUND));

        ensureAssignedAndOpen(counselor, request);

        String resolutionNote = dto.getResolutionNote() != null ? dto.getResolutionNote().trim() : "";
        if (resolutionNote.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Nội dung phản hồi hoàn tất không được để trống");
        }

        // Bắt buộc ghi Request_Actions trước khi chuyển CLOSED để thỏa trigger PostgreSQL fn_request_not_closed()
        requestActionRepository.saveAndFlush(RequestAction.builder()
                .request(request)
                .actionType(ACTION_CLOSED)
                .note("Chuyên viên " + counselor.getFullName() + " phản hồi và hoàn tất yêu cầu")
                .performedBy(counselor)
                .build());

        LocalDateTime now = LocalDateTime.now(TimeConfig.DEFAULT_ZONE);
        request.setStatus(RequestStatus.CLOSED);
        request.setClosedBy(counselor);
        request.setClosedAt(now);
        request.setResolutionNote(resolutionNote);

        SupportRequest saved = supportRequestRepository.saveAndFlush(request);

        systemLogService.log(
                counselorUser,
                LOG_ACTION_CLOSE,
                TARGET_ENTITY,
                saved.getRequestId(),
                LogResult.SUCCESS,
                "Hoàn tất yêu cầu " + saved.getRequestCode()
        );

        eventPublisher.publishEvent(new SupportRequestUpdatedEvent(
                saved.getRequestId(),
                saved.getRequestCode(),
                saved.getStudent().getStudentId(),
                SupportRequestUpdatedEvent.Action.CLOSED,
                counselor.getFullName(),
                resolutionNote
        ));

        SurveyResult latestSurvey = surveyResultRepository
                .findFirstByStudent_StudentIdAndDeletedAtIsNullOrderByCreatedAtDesc(saved.getStudent().getStudentId())
                .orElse(null);
        return toResponse(saved, latestSurvey);
    }

    @Override
    @Transactional
    public CounselorAppointmentResponse scheduleFromRequest(User counselorUser, Integer requestId, ScheduleFromRequestDto dto) {
        Counselor counselor = requireCounselor(counselorUser);
        SupportRequest request = supportRequestRepository.findByIdForUpdate(requestId)
                .filter(r -> r.getSource() == RequestSource.NORMAL)
                .orElseThrow(() -> new AppException(ErrorCode.REQUEST_NOT_FOUND));

        ensureAssignedAndOpen(counselor, request);

        LocalDateTime now = LocalDateTime.now(TimeConfig.DEFAULT_ZONE);
        CounselorAvailability slot = counselorAvailabilityRepository.findById(dto.getAvailabilityId())
                .filter(a -> a.getDeletedAt() == null)
                .filter(a -> a.getCounselor() != null && counselor.getCounselorId().equals(a.getCounselor().getCounselorId()))
                .orElseThrow(() -> new AppException(ErrorCode.AVAILABILITY_NOT_FOUND));

        if (!slot.getStartTime().isAfter(now)) {
            throw new AppException(ErrorCode.APPOINTMENT_TIME_INVALID);
        }
        if (!counselorAvailabilityRepository.findBookedIds(List.of(slot.getAvailabilityId())).isEmpty()) {
            throw new AppException(ErrorCode.SLOT_ALREADY_BOOKED);
        }
        Integer studentId = request.getStudent().getStudentId();
        if (appointmentRepository.existsStudentOverlap(
                studentId, slot.getStartTime(), slot.getEndTime(), AppointmentRepository.ACTIVE_STATUSES)) {
            throw new AppException(ErrorCode.STUDENT_APPOINTMENT_OVERLAP);
        }

        SupportProfile profile = resolveOrCreateProfile(request, counselor);
        if (request.getProfile() == null) {
            request.setProfile(profile);
        }

        String extraNote = (dto.getNote() != null && !dto.getNote().isBlank()) ? dto.getNote().trim() : null;
        String reason = "Từ yêu cầu " + request.getRequestCode() + (extraNote != null ? ": " + extraNote : "");

        // Bắt buộc insert PENDING trước rồi mới chuyển CONFIRMED để thỏa trigger fn_appointment_rules()
        Appointment appointment = appointmentRepository.saveAndFlush(Appointment.builder()
                .student(request.getStudent())
                .counselor(counselor)
                .availability(slot)
                .profile(profile)
                .startTime(slot.getStartTime())
                .endTime(slot.getEndTime())
                .status(AppointmentStatus.PENDING)
                .location(slot.getLocation())
                .reason(reason)
                .build());

        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointment.setConfirmedBy(counselor);
        appointment.setConfirmedAt(now);
        appointment = appointmentRepository.saveAndFlush(appointment);

        // Bắt buộc ghi Request_Actions trước khi chuyển CLOSED để thỏa trigger PostgreSQL fn_request_not_closed()
        requestActionRepository.saveAndFlush(RequestAction.builder()
                .request(request)
                .actionType(ACTION_SCHEDULED)
                .note("Đặt lịch hẹn #" + appointment.getAppointmentId() + " và hoàn tất yêu cầu")
                .performedBy(counselor)
                .build());

        String resolutionNote = "Đã đặt lịch hẹn tham vấn lúc " + slot.getStartTime().format(TIME_DATE_FMT)
                + (extraNote != null ? ". Ghi chú: " + extraNote : "");
        request.setStatus(RequestStatus.CLOSED);
        request.setClosedBy(counselor);
        request.setClosedAt(now);
        request.setResolutionNote(resolutionNote);
        SupportRequest savedRequest = supportRequestRepository.saveAndFlush(request);

        systemLogService.log(
                counselorUser,
                LOG_ACTION_SCHEDULE,
                TARGET_ENTITY,
                savedRequest.getRequestId(),
                LogResult.SUCCESS,
                "Đặt lịch hẹn CONFIRMED #" + appointment.getAppointmentId() + " từ yêu cầu " + savedRequest.getRequestCode()
        );

        eventPublisher.publishEvent(new AppointmentStatusChangedEvent(
                appointment.getAppointmentId(),
                studentId,
                AppointmentStatusChangedEvent.Action.CONFIRMED,
                appointment.getStartTime()
        ));

        return CounselorAppointmentServiceImpl.toResponse(appointment, counselor.getCounselorId());
    }

    private void ensureAssignedAndOpen(Counselor counselor, SupportRequest request) {
        if (request.getStatus() == RequestStatus.CLOSED) {
            throw new AppException(ErrorCode.EVENT_ALREADY_CLOSED);
        }
        if (request.getAssignedTo() == null
                || !counselor.getCounselorId().equals(request.getAssignedTo().getCounselorId())) {
            throw new AppException(ErrorCode.SOS_NOT_ASSIGNEE, "Chỉ chuyên viên đang phụ trách yêu cầu này mới được thực hiện thao tác");
        }
    }

    private SupportProfile resolveOrCreateProfile(SupportRequest request, Counselor counselor) {
        if (request.getProfile() != null) {
            return request.getProfile();
        }
        Optional<SupportProfile> activeOpt = supportProfileRepository.findFirstActiveByStudentId(
                request.getStudent().getStudentId());
        if (activeOpt.isPresent()) {
            return activeOpt.get();
        }
        return supportProfileRepository.saveAndFlush(SupportProfile.builder()
                .student(request.getStudent())
                .assignedCounselor(counselor)
                .receivedDate(LocalDate.now(TimeConfig.DEFAULT_ZONE))
                .status(ProfileStatus.IN_PROGRESS)
                .build());
    }

    private Counselor requireCounselor(User counselorUser) {
        return counselorRepository.findById(counselorUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.COUNSELOR_NOT_FOUND));
    }

    private String normalizeAssignedScope(String assignedScope) {
        if (assignedScope == null || assignedScope.isBlank()) {
            return "all";
        }
        String normalized = assignedScope.trim().toLowerCase(Locale.ROOT);
        if (!normalized.equals("all") && !normalized.equals("unassigned") && !normalized.equals("mine")) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Giá trị assignedScope không hợp lệ. Cho phép: all, unassigned, mine"
            );
        }
        return normalized;
    }

    private boolean matchesScope(SupportRequest request, String scope, Integer myCounselorId) {
        return switch (scope) {
            case "unassigned" -> request.getAssignedTo() == null;
            case "mine" -> request.getAssignedTo() != null
                    && myCounselorId.equals(request.getAssignedTo().getCounselorId());
            default -> true;
        };
    }

    private boolean matchesKeyword(SupportRequest request, String foldedKeyword) {
        if (foldedKeyword.isEmpty()) {
            return true;
        }
        if (foldVietnamese(request.getRequestCode()).contains(foldedKeyword)) {
            return true;
        }
        if (request.getStudent() != null) {
            if (foldVietnamese(request.getStudent().getStudentCode()).contains(foldedKeyword)) {
                return true;
            }
            if (foldVietnamese(request.getStudent().getFullName()).contains(foldedKeyword)) {
                return true;
            }
        }
        return foldVietnamese(request.getDescription()).contains(foldedKeyword);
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

    private String buildAlreadyAcknowledgedMessage(Counselor currentCounselor, SupportRequest request) {
        Counselor existingAssignee = request.getAssignedTo();
        if (existingAssignee != null) {
            if (currentCounselor.getCounselorId().equals(existingAssignee.getCounselorId())) {
                return "Bạn đã tiếp nhận yêu cầu hỗ trợ này trước đó";
            }
            return "Yêu cầu hỗ trợ này đã được chuyên viên " + existingAssignee.getFullName() + " tiếp nhận";
        }
        return ErrorCode.REQUEST_ALREADY_ACKNOWLEDGED.getMessage();
    }

    private CounselorSupportRequestResponse toResponse(SupportRequest request, SurveyResult latestSurvey) {
        CounselorSupportRequestResponse dto = CounselorSupportRequestResponse.from(request, toLatestSurveySummary(latestSurvey));
        if (userAvatarService != null && dto.getStudent() != null && dto.getStudent().getStudentId() != null) {
            dto.getStudent().setAvatarUrl(userAvatarService.resolveAvatarUrl(dto.getStudent().getStudentId()));
        }
        return dto;
    }

    private CounselorSupportRequestResponse.LatestSurveySummaryDto toLatestSurveySummary(SurveyResult sr) {
        if (sr == null) {
            return null;
        }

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

        return CounselorSupportRequestResponse.LatestSurveySummaryDto.builder()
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
            log.warn("Lỗi parse quy tắc tính điểm khảo sát JSON: {}", e.getMessage());
            return null;
        }
    }
}
