package com.se100.se100backend.service.impl;

import com.se100.se100backend.config.TimeConfig;
import com.se100.se100backend.dto.sos.*;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.event.SosStatusUpdatedEvent;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.CounselorSosService;
import com.se100.se100backend.service.SystemLogService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class CounselorSosServiceImpl implements CounselorSosService {

    static final String LOG_ACTION_ACKNOWLEDGE = "ACKNOWLEDGE_SOS";
    static final int DEFAULT_BACKUP_MINUTES = 3;
    static final int DEFAULT_OVERDUE_MINUTES = 8;
    static final List<RequestSource> EMERGENCY_SOURCES = List.of(RequestSource.STUDENT_SOS, RequestSource.COUNSELOR_INITIATED);
    private static final String MISCLICK_CONTENT_PATTERN = "%BÁO BẤM NHẦM%";

    private final SupportRequestRepository supportRequestRepository;
    private final CounselorRepository counselorRepository;
    private final RequestActionRepository requestActionRepository;
    private final SystemConfigRepository systemConfigRepository;
    private final SystemLogService systemLogService;
    private final CallLogRepository callLogRepository;
    private final RequestHandoverRepository requestHandoverRepository;
    private final UserRepository userRepository;
    private final EmergencyAlertRepository emergencyAlertRepository;
    private final RequestUpdateRepository requestUpdateRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public CounselorSosServiceImpl(
            SupportRequestRepository supportRequestRepository,
            CounselorRepository counselorRepository,
            RequestActionRepository requestActionRepository,
            SystemConfigRepository systemConfigRepository,
            SystemLogService systemLogService,
            CallLogRepository callLogRepository,
            RequestHandoverRepository requestHandoverRepository,
            UserRepository userRepository
    ) {
        this(supportRequestRepository, counselorRepository, requestActionRepository, systemConfigRepository,
                systemLogService, callLogRepository, requestHandoverRepository, userRepository,
                null, null, null, Clock.system(TimeConfig.DEFAULT_ZONE));
    }

    @Autowired
    public CounselorSosServiceImpl(
            SupportRequestRepository supportRequestRepository,
            CounselorRepository counselorRepository,
            RequestActionRepository requestActionRepository,
            SystemConfigRepository systemConfigRepository,
            SystemLogService systemLogService,
            CallLogRepository callLogRepository,
            RequestHandoverRepository requestHandoverRepository,
            UserRepository userRepository,
            EmergencyAlertRepository emergencyAlertRepository,
            RequestUpdateRepository requestUpdateRepository,
            ApplicationEventPublisher eventPublisher,
            Clock clock
    ) {
        this.supportRequestRepository = supportRequestRepository;
        this.counselorRepository = counselorRepository;
        this.requestActionRepository = requestActionRepository;
        this.systemConfigRepository = systemConfigRepository;
        this.systemLogService = systemLogService;
        this.callLogRepository = callLogRepository;
        this.requestHandoverRepository = requestHandoverRepository;
        this.userRepository = userRepository;
        this.emergencyAlertRepository = emergencyAlertRepository;
        this.requestUpdateRepository = requestUpdateRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock != null ? clock : Clock.system(TimeConfig.DEFAULT_ZONE);
    }

    private Clock effectiveClock() {
        return clock != null ? clock : Clock.system(TimeConfig.DEFAULT_ZONE);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CounselorSosResponse> listActive(User counselor) {
        return listQueue(counselor, false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CounselorSosResponse> listQueue(User counselor, boolean includeClosed) {
        Minutes minutes = minutes();
        LocalDateTime closedSince = LocalDateTime.now(effectiveClock()).minusHours(24);
        List<SupportRequest> filtered = supportRequestRepository.findAllActiveBySourcesWithDetails(EMERGENCY_SOURCES).stream()
                .filter(r -> r.getStatus() != RequestStatus.CLOSED
                        || (includeClosed && r.getDeletedAt() == null
                            && (r.getClosedAt() == null || !r.getClosedAt().isBefore(closedSince))))
                .toList();
        return mapWithTriage(filtered, counselor, minutes, false);
    }

    @Override
    @Transactional
    public CounselorSosResponse getDetail(User counselor, Integer requestId) {
        return getDetail(counselor, requestId, true);
    }

    @Override
    @Transactional
    public CounselorSosResponse getDetail(User counselor, Integer requestId, boolean audit) {
        SupportRequest request = supportRequestRepository.findActiveByIdAndSourcesWithDetails(requestId, EMERGENCY_SOURCES)
                .orElseThrow(() -> new AppException(ErrorCode.REQUEST_NOT_FOUND));
        if (audit && counselor != null) {
            systemLogService.log(counselor, "VIEW_SOS_DETAIL", "SupportRequest", requestId, LogResult.SUCCESS,
                    "Xem chi tiết sự kiện SOS " + request.getRequestCode());
        }
        return mapWithTriage(List.of(request), counselor, minutes(), true).getFirst();
    }

    @Override
    @Transactional
    public CounselorSosResponse acknowledge(User counselorUser, Integer requestId) {
        Counselor counselor = counselorRepository.findById(counselorUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.COUNSELOR_NOT_FOUND));
        // Khóa dòng: hai chuyên viên bấm cùng lúc thì người sau chờ, rồi thấy sự kiện đã có người nhận
        SupportRequest request = supportRequestRepository.findByIdForUpdate(requestId)
                .filter(r -> EMERGENCY_SOURCES.contains(r.getSource()))
                .orElseThrow(() -> new AppException(ErrorCode.REQUEST_NOT_FOUND));

        if (request.getStatus() == RequestStatus.CLOSED) {
            deny(counselorUser, requestId, ErrorCode.EVENT_ALREADY_CLOSED.getMessage());
            throw new AppException(ErrorCode.EVENT_ALREADY_CLOSED);
        }
        if (request.getAssignedTo() != null || request.getAcknowledgedAt() != null) {
            String message = request.getAssignedTo() != null
                    && request.getAssignedTo().getCounselorId().equals(counselor.getCounselorId())
                    ? "Bạn đã tiếp nhận sự kiện SOS này"
                    : "Sự kiện SOS đã được chuyên viên "
                      + (request.getAssignedTo() != null ? request.getAssignedTo().getFullName() : "khác") + " tiếp nhận";
            deny(counselorUser, requestId, message);
            throw new AppException(ErrorCode.REQUEST_ALREADY_ACKNOWLEDGED, message);
        }
        // OVERDUE hoặc NEED_RECONTACT (do tất cả cảnh báo ban đầu thất bại) vẫn cho tiếp nhận khi chưa có người nhận
        if (request.getStatus() != RequestStatus.PENDING
                && request.getStatus() != RequestStatus.OVERDUE
                && request.getStatus() != RequestStatus.NEED_RECONTACT) {
            deny(counselorUser, requestId, ErrorCode.REQUEST_STATUS_INVALID_FOR_ACKNOWLEDGE.getMessage());
            throw new AppException(ErrorCode.REQUEST_STATUS_INVALID_FOR_ACKNOWLEDGE);
        }

        request.setStatus(RequestStatus.ACKNOWLEDGED);
        request.setAssignedTo(counselor);
        request.setAcknowledgedAt(LocalDateTime.now(effectiveClock()));
        SupportRequest saved = supportRequestRepository.saveAndFlush(request);

        requestActionRepository.save(RequestAction.builder()
                .request(saved)
                .actionType("ACKNOWLEDGED")
                .note("Chuyên viên " + counselor.getFullName() + " tiếp nhận SOS")
                .performedBy(counselor)
                .build());
        systemLogService.log(counselorUser, LOG_ACTION_ACKNOWLEDGE, "SupportRequest", saved.getRequestId(),
                LogResult.SUCCESS, "Tiếp nhận SOS " + saved.getRequestCode());

        publishContactSync(saved.getRequestId(), "ACKNOWLEDGED",
                "Chuyên viên đã tiếp nhận SOS",
                "Chuyên viên " + counselor.getFullName() + " đang trực tiếp phụ trách hỗ trợ sinh viên.");

        return mapSingle(saved, counselorUser, minutes(), true);
    }

    @Override
    @Transactional
    public CounselorSosResponse logStudentCall(User counselorUser, Integer requestId, SosCallRequest body) {
        Owned o = lockOwned(counselorUser, requestId, "LOG_SOS_CALL");
        callLogRepository.save(CallLog.builder()
                .request(o.request())
                .targetType(CallTarget.STUDENT)
                .calledBy(o.counselor())
                .calledAt(LocalDateTime.now(effectiveClock()))
                .result(body.result())
                .note(trimToNull(body.note()))
                .build());
        if (body.result() == CallResult.NO_ANSWER || body.result() == CallResult.BUSY || body.result() == CallResult.WRONG_NUMBER) {
            o.request().setStatus(RequestStatus.NEED_RECONTACT);
        } else if (o.request().getStatus() == RequestStatus.ACKNOWLEDGED
                || o.request().getStatus() == RequestStatus.NEED_RECONTACT
                || o.request().getStatus() == RequestStatus.OVERDUE
                || o.request().getStatus() == RequestStatus.PENDING) {
            o.request().setStatus(RequestStatus.IN_PROGRESS);
        }
        return respond(counselorUser, saveWithAction(o, counselorUser, "CALL_LOGGED", "LOG_SOS_CALL", "Kết quả: " + body.result(), body.note()));
    }

    @Override
    @Transactional
    public CounselorSosResponse handover(User counselorUser, Integer requestId, SosHandoverRequest body) {
        Owned o = lockOwned(counselorUser, requestId, "HANDOVER_SOS");
        Counselor target = counselorRepository.findById(body.toCounselorId())
                .filter(c -> !c.getCounselorId().equals(o.counselor().getCounselorId()))
                .filter(c -> c.getUser() != null && c.getUser().isActive())
                .orElseThrow(() -> new AppException(ErrorCode.HANDOVER_TARGET_INVALID));
        // Trigger trg_request_handover tự đổi AssignedTo trong DB; đặt lại trên entity cho khớp
        requestHandoverRepository.saveAndFlush(RequestHandover.builder()
                .request(o.request())
                .fromCounselor(o.counselor())
                .toCounselor(target)
                .note(body.note().trim())
                .build());
        o.request().setAssignedTo(target);
        SupportRequest saved = saveWithAction(o, counselorUser, "HANDOVER", "HANDOVER_SOS", "Bàn giao cho " + target.getFullName(),
                "Cho " + target.getFullName() + " — " + body.note().trim());

        publishContactSync(saved.getRequestId(), "HANDOVER",
                "Cập nhật chuyên viên phụ trách",
                "Sự kiện SOS đã được bàn giao sang chuyên viên " + target.getFullName() + ".");

        return respond(counselorUser, saved);
    }

    @Override
    @Transactional
    public CounselorSosResponse markFalseSos(User counselorUser, Integer requestId, SosFalseRequest body) {
        Owned o = lockOwned(counselorUser, requestId, "MARK_FALSE_SOS");
        SupportRequest r = o.request();
        if (r.getSource() != RequestSource.STUDENT_SOS) {
            String msg = "Chỉ có thể đánh dấu bấm nhầm cho sự kiện SOS do sinh viên gửi";
            deny(counselorUser, "MARK_FALSE_SOS", requestId, msg);
            throw new AppException(ErrorCode.INVALID_REQUEST, msg);
        }
        if (Boolean.TRUE.equals(r.getIsFalseSos())) {
            throw new AppException(ErrorCode.SOS_ALREADY_MARKED_FALSE);
        }
        // Chỉ kết luận bấm nhầm sau khi đã liên lạc được với sinh viên (giống điều kiện đóng sự kiện)
        if (!callLogRepository.existsByRequestRequestIdAndTargetType(requestId, CallTarget.STUDENT)) {
            String msg = "Cần gọi và ghi nhật ký cuộc gọi với sinh viên trước khi đánh dấu SOS bấm nhầm";
            deny(counselorUser, "MARK_FALSE_SOS", requestId, msg);
            throw new AppException(ErrorCode.INVALID_REQUEST, msg);
        }
        r.setIsFalseSos(true);
        r.setFalseSosReason(body.reason().trim());
        r.setFalseSosMarkedBy(o.counselor());
        r.setFalseSosMarkedAt(LocalDateTime.now(effectiveClock()));
        SupportRequest saved = saveWithAction(o, counselorUser, "FALSE_SOS_MARKED", "MARK_FALSE_SOS", "Đánh dấu bấm nhầm", body.reason());

        publishContactSync(saved.getRequestId(), "FALSE_SOS",
                "Đính chính tín hiệu SOS",
                "Chuyên viên xác nhận tín hiệu SOS là do bấm nhầm, sinh viên hiện an toàn.");

        return respond(counselorUser, saved);
    }

    @Override
    @Transactional
    public CounselorSosResponse close(User counselorUser, Integer requestId, SosCloseRequest body) {
        Owned o = lockOwned(counselorUser, requestId, "CLOSE_SOS");
        if (o.request().getSource() == RequestSource.STUDENT_SOS
                && !callLogRepository.existsByRequestRequestIdAndTargetType(requestId, CallTarget.STUDENT)) {
            deny(counselorUser, "CLOSE_SOS", requestId, ErrorCode.CANNOT_CLOSE_WITHOUT_CALL_LOG.getMessage());
            throw new AppException(ErrorCode.CANNOT_CLOSE_WITHOUT_CALL_LOG);
        }
        // Ghi hành động trước khi đóng: trigger trg_not_closed chặn ghi thêm vào sự kiện đã CLOSED
        saveWithAction(o, counselorUser, "CLOSED", "CLOSE_SOS", "Kết thúc sự kiện", body.resolutionNote());
        SupportRequest r = o.request();
        r.setResolutionNote(body.resolutionNote().trim());
        r.setStatus(RequestStatus.CLOSED);
        r.setClosedBy(o.counselor());
        r.setClosedAt(LocalDateTime.now(effectiveClock()));
        SupportRequest closed = supportRequestRepository.saveAndFlush(r);

        publishContactSync(closed.getRequestId(), "CLOSED",
                "Sự kiện SOS đã kết thúc",
                Boolean.TRUE.equals(closed.getIsFalseSos())
                        ? "Sự kiện SOS bấm nhầm đã được đóng, sinh viên an toàn."
                        : "Sự kiện khẩn cấp đã được chuyên viên xử lý và kết thúc.");

        return mapSingle(closed, counselorUser, minutes(), false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SosCounselorOption> handoverCandidates(User counselorUser) {
        List<Integer> activeIds = userRepository.findActiveByRoleAndStatus(UserRole.COUNSELOR, UserStatus.ACTIVE).stream()
                .map(User::getUserId)
                .filter(id -> !id.equals(counselorUser.getUserId()))
                .toList();
        return counselorRepository.findAllById(activeIds).stream()
                .map(c -> new SosCounselorOption(c.getCounselorId(), c.getFullName(), c.getSpecialization()))
                .sorted(Comparator.comparing(SosCounselorOption::fullName))
                .toList();
    }

    private void publishContactSync(Integer requestId, String updateKind, String title, String body) {
        if (eventPublisher != null && requestId != null) {
            eventPublisher.publishEvent(new SosStatusUpdatedEvent(requestId, updateKind, title, body));
        }
    }

    private CounselorSosResponse mapSingle(SupportRequest request, User viewer, Minutes minutes, boolean withHistory) {
        return mapWithTriage(List.of(request), viewer, minutes, withHistory).getFirst();
    }

    private List<CounselorSosResponse> mapWithTriage(List<SupportRequest> requests, User viewer, Minutes minutes, boolean withHistory) {
        if (requests.isEmpty()) {
            return List.of();
        }
        List<Integer> ids = requests.stream().map(SupportRequest::getRequestId).filter(Objects::nonNull).toList();
        Map<Integer, CounselorSosResponse.AlertSummaryItem> summaries = loadAlertSummaries(ids);
        Set<Integer> misclickUpdateIds = loadMisclickRequestIds(ids);
        // Danh sách hàng đợi không tải lịch sử cuộc gọi; vẫn cần biết đã gọi sinh viên chưa (thẻ "Chưa gọi sinh viên")
        Set<Integer> studentCalledIds = new HashSet<>(callLogRepository.findRequestIdsWithTarget(ids, CallTarget.STUDENT));

        int myActiveCount = 0;
        if (viewer != null) {
            myActiveCount = (int) requests.stream()
                    .filter(r -> r.getStatus() != RequestStatus.CLOSED
                            && r.getAssignedTo() != null
                            && Objects.equals(r.getAssignedTo().getCounselorId(), viewer.getUserId()))
                    .count();
        }
        final int viewerActive = myActiveCount;
        return requests.stream()
                .map(r -> {
                    boolean misclickNote = Boolean.TRUE.equals(r.getIsFalseSos()) || misclickUpdateIds.contains(r.getRequestId());
                    CounselorSosResponse.AlertSummaryItem summary = summaries.getOrDefault(
                            r.getRequestId(), CounselorSosResponse.AlertSummaryItem.empty());
                    return toResponse(r, viewer, minutes, withHistory, summary, misclickNote, viewerActive,
                            studentCalledIds.contains(r.getRequestId()));
                })
                .toList();
    }

    private Map<Integer, CounselorSosResponse.AlertSummaryItem> loadAlertSummaries(List<Integer> requestIds) {
        if (emergencyAlertRepository == null || requestIds.isEmpty()) {
            return Map.of();
        }
        List<Object[]> rows = emergencyAlertRepository.findAlertSummariesByRequestIds(requestIds);
        if (rows == null || rows.isEmpty()) {
            return Map.of();
        }
        Map<Integer, int[]> counts = new HashMap<>();
        Map<Integer, Boolean> fallbackFlags = new HashMap<>();
        for (Object[] row : rows) {
            Integer reqId = (Integer) row[0];
            DeliveryStatus status = (DeliveryStatus) row[1];
            Object ack = row[2];
            Boolean canHelp = (Boolean) row[3];
            Boolean fallback = (Boolean) row[4];

            int[] c = counts.computeIfAbsent(reqId, ignored -> new int[7]);
            c[0]++; // total
            if (status == DeliveryStatus.DELIVERED) c[1]++;
            if (status == DeliveryStatus.FAILED) c[2]++;
            if (status == DeliveryStatus.BLOCKED || status == DeliveryStatus.CANCELLED) c[3]++;
            if (ack != null) c[4]++;
            if (Boolean.TRUE.equals(canHelp)) c[5]++;
            if (Boolean.FALSE.equals(canHelp)) c[6]++;
            if (Boolean.TRUE.equals(fallback)) fallbackFlags.put(reqId, true);
        }
        Map<Integer, CounselorSosResponse.AlertSummaryItem> result = new HashMap<>();
        counts.forEach((id, c) -> result.put(id, new CounselorSosResponse.AlertSummaryItem(
                c[0], c[1], c[2], c[3], c[4], c[5], c[6], fallbackFlags.getOrDefault(id, false))));
        return result;
    }

    private Set<Integer> loadMisclickRequestIds(List<Integer> requestIds) {
        if (requestUpdateRepository == null || requestIds.isEmpty()) {
            return Set.of();
        }
        List<Integer> found = requestUpdateRepository.findRequestIdsWithContentLike(requestIds, MISCLICK_CONTENT_PATTERN);
        return (found == null || found.isEmpty()) ? Set.of() : new HashSet<>(found);
    }

    private record Owned(Counselor counselor, SupportRequest request) {}

    /** Khóa dòng và kiểm tra: là SOS, chưa đóng, người gọi đang phụ trách */
    private Owned lockOwned(User counselorUser, Integer requestId, String logAction) {
        Counselor counselor = counselorRepository.findById(counselorUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.COUNSELOR_NOT_FOUND));
        SupportRequest request = supportRequestRepository.findByIdForUpdate(requestId)
                .filter(r -> EMERGENCY_SOURCES.contains(r.getSource()))
                .orElseThrow(() -> new AppException(ErrorCode.REQUEST_NOT_FOUND));
        if (request.getStatus() == RequestStatus.CLOSED) {
            deny(counselorUser, logAction, requestId, ErrorCode.EVENT_ALREADY_CLOSED.getMessage());
            throw new AppException(ErrorCode.EVENT_ALREADY_CLOSED);
        }
        if (request.getAssignedTo() == null || !request.getAssignedTo().getCounselorId().equals(counselor.getCounselorId())) {
            deny(counselorUser, logAction, requestId, ErrorCode.SOS_NOT_ASSIGNEE.getMessage());
            throw new AppException(ErrorCode.SOS_NOT_ASSIGNEE);
        }
        return new Owned(counselor, request);
    }

    /** Lưu sự kiện, ghi Request_Actions (kèm ghi chú) và System_Logs (chỉ tóm tắt, không chứa ghi chú) */
    private SupportRequest saveWithAction(Owned o, User counselorUser, String actionType, String logAction,
                                          String logSummary, String actionNote) {
        SupportRequest saved = supportRequestRepository.saveAndFlush(o.request());
        requestActionRepository.save(RequestAction.builder()
                .request(saved)
                .actionType(actionType)
                .note(trimToNull(actionNote))
                .performedBy(o.counselor())
                .build());
        systemLogService.log(counselorUser, logAction, "SupportRequest", saved.getRequestId(),
                LogResult.SUCCESS, logSummary + " " + saved.getRequestCode());
        return saved;
    }

    private CounselorSosResponse respond(User viewer, SupportRequest saved) {
        return mapSingle(saved, viewer, minutes(), false);
    }

    private static String trimToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private void deny(User counselorUser, Integer requestId, String note) {
        deny(counselorUser, LOG_ACTION_ACKNOWLEDGE, requestId, note);
    }

    private void deny(User counselorUser, String action, Integer requestId, String note) {
        systemLogService.log(counselorUser, action, "SupportRequest", requestId, LogResult.DENIED, note);
    }

    record Minutes(int backup, int overdue) {}

    private Minutes minutes() {
        return systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)
                .map(c -> new Minutes(positiveOr(c.getBackupEscalationMinutes(), DEFAULT_BACKUP_MINUTES),
                        positiveOr(c.getOverdueMinutes(), DEFAULT_OVERDUE_MINUTES)))
                .orElse(new Minutes(DEFAULT_BACKUP_MINUTES, DEFAULT_OVERDUE_MINUTES));
    }

    static int positiveOr(Integer value, int fallback) {
        return value != null && value > 0 ? value : fallback;
    }

    private static CounselorSosResponse toResponse(SupportRequest r,
                                                   User viewer,
                                                   Minutes minutes,
                                                   boolean withHistory,
                                                   CounselorSosResponse.AlertSummaryItem alertSummary,
                                                   boolean hasMisclickNote,
                                                   int myActiveSosCount,
                                                   boolean hasStudentCallLog) {
        Counselor assigned = r.getAssignedTo();
        List<CallLog> calls = r.getCallLogs() == null ? List.of() : r.getCallLogs();
        return CounselorSosResponse.builder()
                .requestId(r.getRequestId())
                .requestCode(r.getRequestCode())
                .source(r.getSource())
                .status(r.getStatus())
                .description(r.getSource() == RequestSource.COUNSELOR_INITIATED ? r.getDescription() : null)
                .studentId(r.getStudent().getStudentId())
                .studentCode(r.getStudent().getStudentCode())
                .studentName(r.getStudent().getFullName())
                .contactPhone(r.getContactPhone())
                .latitude(r.getLatitude())
                .longitude(r.getLongitude())
                .triggeredAt(r.getTriggeredAt())
                .createdAt(r.getCreatedAt())
                .backupDueAt(r.getCreatedAt() == null ? null : r.getCreatedAt().plusMinutes(minutes.backup()))
                .overdueDueAt(r.getCreatedAt() == null ? null : r.getCreatedAt().plusMinutes(minutes.overdue()))
                .escalatedToSupervisorAt(r.getEscalatedToSupervisorAt())
                .outOfHours(Boolean.TRUE.equals(r.getIsOutOfHours()))
                .falseSos(Boolean.TRUE.equals(r.getIsFalseSos()))
                .falseSosReason(r.getFalseSosReason())
                .resolutionNote(r.getResolutionNote())
                .closedAt(r.getClosedAt())
                .backupNotifiedAt(r.getBackupNotifiedAt())
                .acknowledgedAt(r.getAcknowledgedAt())
                .assignedToId(assigned == null ? null : assigned.getCounselorId())
                .assignedToName(assigned == null ? null : assigned.getFullName())
                .assignedToMe(assigned != null && viewer != null && assigned.getCounselorId().equals(viewer.getUserId()))
                .shiftId(r.getShift() != null ? r.getShift().getShiftId() : null)
                .hasMisclickNote(hasMisclickNote)
                .myActiveSosCount(myActiveSosCount)
                .alertSummary(alertSummary != null ? alertSummary : CounselorSosResponse.AlertSummaryItem.empty())
                .hasStudentCallLog(hasStudentCallLog)
                .callLogs(!withHistory ? null : calls.stream()
                        .map(c -> new CounselorSosResponse.CallLogItem(c.getCallId(), c.getTargetType(), c.getResult(),
                                c.getNote(), c.getCalledAt(), c.getCalledBy() == null ? null : c.getCalledBy().getFullName()))
                        .toList())
                .actions(!withHistory || r.getActions() == null ? null : r.getActions().stream()
                        .map(a -> new CounselorSosResponse.ActionItem(a.getActionId(), a.getActionType(), a.getNote(),
                                a.getPerformedAt(), a.getPerformedBy() == null ? null : a.getPerformedBy().getFullName()))
                        .toList())
                .alerts(!withHistory || r.getAlerts() == null ? null : r.getAlerts().stream()
                        .filter(a -> a.getDeletedAt() == null)
                        .map(a -> {
                            EmergencyContact c = a.getContact();
                            String label = a.getRecipientType() == RecipientType.SCHOOL_FOCAL_POINT
                                    ? "Đầu mối Phòng CTSV"
                                    : (c == null ? "Người liên hệ khẩn cấp"
                                    : (c.getRelationship() != null && !c.getRelationship().isBlank()
                                    ? c.getRelationship() + " - " + c.getFullName()
                                    : c.getFullName()));
                            return new CounselorSosResponse.AlertItem(
                                    a.getAlertId(),
                                    a.getRecipientType(),
                                    c == null ? null : c.getContactId(),
                                    label,
                                    c == null ? null : c.getPriority(),
                                    a.getSharingBasis(),
                                    Boolean.TRUE.equals(a.getUsedSchoolFallback()),
                                    a.getDeliveryStatus(),
                                    a.getSentAt(),
                                    a.getRecipientAck(),
                                    a.getCanHelp()
                            );
                        })
                        .toList())
                .updates(!withHistory || r.getUpdates() == null ? null : r.getUpdates().stream()
                        .map(u -> new CounselorSosResponse.UpdateItem(u.getUpdateId(), u.getContent(), u.getCreatedAt()))
                        .toList())
                .build();
    }
}
