package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.sos.*;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.CounselorSosService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CounselorSosServiceImpl implements CounselorSosService {

    static final String LOG_ACTION_ACKNOWLEDGE = "ACKNOWLEDGE_SOS";
    static final int DEFAULT_BACKUP_MINUTES = 3;
    static final int DEFAULT_OVERDUE_MINUTES = 8;

    private final SupportRequestRepository supportRequestRepository;
    private final CounselorRepository counselorRepository;
    private final RequestActionRepository requestActionRepository;
    private final SystemConfigRepository systemConfigRepository;
    private final SystemLogService systemLogService;
    private final CallLogRepository callLogRepository;
    private final RequestHandoverRepository requestHandoverRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public List<CounselorSosResponse> listActive(User counselor) {
        return listQueue(counselor, false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CounselorSosResponse> listQueue(User counselor, boolean includeClosed) {
        Minutes minutes = minutes();
        LocalDateTime closedSince = LocalDateTime.now().minusHours(24);
        return supportRequestRepository.findAllActiveBySourceWithDetails(RequestSource.STUDENT_SOS).stream()
                .filter(r -> r.getStatus() != RequestStatus.CLOSED
                        || (includeClosed && !Boolean.TRUE.equals(r.getDeletedAt() != null)
                            && (r.getClosedAt() == null || !r.getClosedAt().isBefore(closedSince))))
                .map(r -> toResponse(r, counselor, minutes, false))
                .toList();
    }

    @Override
    @Transactional
    public CounselorSosResponse getDetail(User counselor, Integer requestId) {
        return getDetail(counselor, requestId, true);
    }

    @Override
    @Transactional
    public CounselorSosResponse getDetail(User counselor, Integer requestId, boolean audit) {
        SupportRequest request = supportRequestRepository.findActiveByIdAndSourceWithDetails(requestId, RequestSource.STUDENT_SOS)
                .orElseThrow(() -> new AppException(ErrorCode.REQUEST_NOT_FOUND));
        if (audit && counselor != null) {
            systemLogService.log(counselor, "VIEW_SOS_DETAIL", "SupportRequest", requestId, LogResult.SUCCESS,
                    "Xem chi tiết sự kiện SOS " + request.getRequestCode());
        }
        return toResponse(request, counselor, minutes(), true);
    }

    @Override
    @Transactional
    public CounselorSosResponse acknowledge(User counselorUser, Integer requestId) {
        Counselor counselor = counselorRepository.findById(counselorUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.COUNSELOR_NOT_FOUND));
        // Khóa dòng: hai chuyên viên bấm cùng lúc thì người sau chờ, rồi thấy sự kiện đã có người nhận
        SupportRequest request = supportRequestRepository.findByIdForUpdate(requestId)
                .filter(r -> r.getSource() == RequestSource.STUDENT_SOS)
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
        // OVERDUE: đã leo thang giám sát nhưng vẫn chưa ai nhận, vẫn cho tiếp nhận
        if (request.getStatus() != RequestStatus.PENDING && request.getStatus() != RequestStatus.OVERDUE) {
            deny(counselorUser, requestId, ErrorCode.REQUEST_STATUS_INVALID_FOR_ACKNOWLEDGE.getMessage());
            throw new AppException(ErrorCode.REQUEST_STATUS_INVALID_FOR_ACKNOWLEDGE);
        }

        request.setStatus(RequestStatus.ACKNOWLEDGED);
        request.setAssignedTo(counselor);
        request.setAcknowledgedAt(LocalDateTime.now());
        SupportRequest saved = supportRequestRepository.saveAndFlush(request);

        requestActionRepository.save(RequestAction.builder()
                .request(saved)
                .actionType("ACKNOWLEDGED")
                .note("Chuyên viên " + counselor.getFullName() + " tiếp nhận SOS")
                .performedBy(counselor)
                .build());
        systemLogService.log(counselorUser, LOG_ACTION_ACKNOWLEDGE, "SupportRequest", saved.getRequestId(),
                LogResult.SUCCESS, "Tiếp nhận SOS " + saved.getRequestCode());

        return toResponse(saved, counselorUser, minutes(), true);
    }

    @Override
    @Transactional
    public CounselorSosResponse logStudentCall(User counselorUser, Integer requestId, SosCallRequest body) {
        Owned o = lockOwned(counselorUser, requestId, "LOG_SOS_CALL");
        callLogRepository.save(CallLog.builder()
                .request(o.request())
                .targetType(CallTarget.STUDENT)
                .calledBy(o.counselor())
                .calledAt(LocalDateTime.now())
                .result(body.result())
                .note(trimToNull(body.note()))
                .build());
        if (o.request().getStatus() == RequestStatus.ACKNOWLEDGED) {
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
        return respond(counselorUser, saveWithAction(o, counselorUser, "HANDOVER", "HANDOVER_SOS", "Bàn giao cho " + target.getFullName(),
                "Cho " + target.getFullName() + " — " + body.note().trim()));
    }

    @Override
    @Transactional
    public CounselorSosResponse markFalseSos(User counselorUser, Integer requestId, SosFalseRequest body) {
        Owned o = lockOwned(counselorUser, requestId, "MARK_FALSE_SOS");
        SupportRequest r = o.request();
        if (Boolean.TRUE.equals(r.getIsFalseSos())) {
            throw new AppException(ErrorCode.SOS_ALREADY_MARKED_FALSE);
        }
        r.setIsFalseSos(true);
        r.setFalseSosReason(body.reason().trim());
        r.setFalseSosMarkedBy(o.counselor());
        r.setFalseSosMarkedAt(LocalDateTime.now());
        return respond(counselorUser, saveWithAction(o, counselorUser, "FALSE_SOS_MARKED", "MARK_FALSE_SOS", "Đánh dấu bấm nhầm", body.reason()));
    }

    @Override
    @Transactional
    public CounselorSosResponse close(User counselorUser, Integer requestId, SosCloseRequest body) {
        Owned o = lockOwned(counselorUser, requestId, "CLOSE_SOS");
        if (!callLogRepository.existsByRequestRequestIdAndTargetType(requestId, CallTarget.STUDENT)) {
            deny(counselorUser, "CLOSE_SOS", requestId, ErrorCode.CANNOT_CLOSE_WITHOUT_CALL_LOG.getMessage());
            throw new AppException(ErrorCode.CANNOT_CLOSE_WITHOUT_CALL_LOG);
        }
        // Ghi hành động trước khi đóng: trigger trg_not_closed chặn ghi thêm vào sự kiện đã CLOSED
        saveWithAction(o, counselorUser, "CLOSED", "CLOSE_SOS", "Kết thúc sự kiện", body.resolutionNote());
        SupportRequest r = o.request();
        r.setResolutionNote(body.resolutionNote().trim());
        r.setStatus(RequestStatus.CLOSED);
        r.setClosedBy(o.counselor());
        r.setClosedAt(LocalDateTime.now());
        return toResponse(supportRequestRepository.saveAndFlush(r), counselorUser, minutes(), false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SosCounselorOption> handoverCandidates(User counselorUser) {
        List<Integer> activeIds = userRepository.findActiveByRoleAndStatus(UserRole.COUNSELOR, UserStatus.ACTIVE).stream()
                .map(User::getUserId)
                .filter(id -> !id.equals(counselorUser.getUserId()))
                .toList();
        return counselorRepository.findAllById(activeIds).stream()
                .map(c -> new SosCounselorOption(c.getCounselorId(), c.getFullName()))
                .sorted(Comparator.comparing(SosCounselorOption::fullName))
                .toList();
    }

    private record Owned(Counselor counselor, SupportRequest request) {}

    /** Khóa dòng và kiểm tra: là SOS, chưa đóng, người gọi đang phụ trách */
    private Owned lockOwned(User counselorUser, Integer requestId, String logAction) {
        Counselor counselor = counselorRepository.findById(counselorUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.COUNSELOR_NOT_FOUND));
        SupportRequest request = supportRequestRepository.findByIdForUpdate(requestId)
                .filter(r -> r.getSource() == RequestSource.STUDENT_SOS)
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
        return toResponse(saved, viewer, minutes(), false);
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

    private static CounselorSosResponse toResponse(SupportRequest r, User viewer, Minutes minutes, boolean withHistory) {
        Counselor assigned = r.getAssignedTo();
        List<CallLog> calls = r.getCallLogs() == null ? List.of() : r.getCallLogs();
        return CounselorSosResponse.builder()
                .requestId(r.getRequestId())
                .requestCode(r.getRequestCode())
                .status(r.getStatus())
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
                .assignedToMe(assigned != null && assigned.getCounselorId().equals(viewer.getUserId()))
                .hasStudentCallLog(withHistory && calls.stream().anyMatch(c -> c.getTargetType() == CallTarget.STUDENT))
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
