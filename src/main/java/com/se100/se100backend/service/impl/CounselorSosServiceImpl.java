package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.sos.CounselorSosResponse;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.RequestAction;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.RequestActionRepository;
import com.se100.se100backend.repository.SupportRequestRepository;
import com.se100.se100backend.repository.SystemConfigRepository;
import com.se100.se100backend.service.CounselorSosService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CounselorSosServiceImpl implements CounselorSosService {

    static final String LOG_ACTION_ACKNOWLEDGE = "ACKNOWLEDGE_SOS";
    static final int DEFAULT_BACKUP_MINUTES = 3;

    private final SupportRequestRepository supportRequestRepository;
    private final CounselorRepository counselorRepository;
    private final RequestActionRepository requestActionRepository;
    private final SystemConfigRepository systemConfigRepository;
    private final SystemLogService systemLogService;

    @Override
    @Transactional(readOnly = true)
    public List<CounselorSosResponse> listActive(User counselor) {
        int backupMinutes = backupMinutes();
        return supportRequestRepository.findAllActiveBySourceWithDetails(RequestSource.STUDENT_SOS).stream()
                .filter(r -> r.getStatus() != RequestStatus.CLOSED && !Boolean.TRUE.equals(r.getIsFalseSos()))
                .map(r -> toResponse(r, counselor, backupMinutes))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CounselorSosResponse getDetail(User counselor, Integer requestId) {
        SupportRequest request = supportRequestRepository.findActiveByIdAndSourceWithDetails(requestId, RequestSource.STUDENT_SOS)
                .orElseThrow(() -> new AppException(ErrorCode.REQUEST_NOT_FOUND));
        return toResponse(request, counselor, backupMinutes());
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

        return toResponse(saved, counselorUser, backupMinutes());
    }

    private void deny(User counselorUser, Integer requestId, String note) {
        systemLogService.log(counselorUser, LOG_ACTION_ACKNOWLEDGE, "SupportRequest", requestId, LogResult.DENIED, note);
    }

    private int backupMinutes() {
        return systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)
                .map(c -> c.getBackupEscalationMinutes())
                .filter(m -> m != null && m > 0)
                .orElse(DEFAULT_BACKUP_MINUTES);
    }

    private static CounselorSosResponse toResponse(SupportRequest r, User viewer, int backupMinutes) {
        Counselor assigned = r.getAssignedTo();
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
                .backupDueAt(r.getCreatedAt() == null ? null : r.getCreatedAt().plusMinutes(backupMinutes))
                .backupNotifiedAt(r.getBackupNotifiedAt())
                .acknowledgedAt(r.getAcknowledgedAt())
                .assignedToId(assigned == null ? null : assigned.getCounselorId())
                .assignedToName(assigned == null ? null : assigned.getFullName())
                .assignedToMe(assigned != null && assigned.getCounselorId().equals(viewer.getUserId()))
                .build();
    }
}
