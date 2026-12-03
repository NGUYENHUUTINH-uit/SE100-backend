package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.LinkedStudentResponse;
import com.se100.se100backend.dto.contact.ContactAlertDetailResponse;
import com.se100.se100backend.dto.contact.ContactAlertSummaryResponse;
import com.se100.se100backend.dto.contact.ContactAlertsListResponse;
import com.se100.se100backend.entity.EmergencyAlert;
import com.se100.se100backend.entity.EmergencyContact;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ContactAlertResponseAction;
import com.se100.se100backend.enums.DeliveryStatus;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.event.ContactAlertRespondedEvent;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.EmergencyAlertRepository;
import com.se100.se100backend.repository.EmergencyContactRepository;
import com.se100.se100backend.service.ContactAlertService;
import com.se100.se100backend.service.SharingPermissionService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ContactAlertServiceImpl implements ContactAlertService {

    private static final int NO_RESPONSE_MINUTES = 10;
    private static final int MAX_PAGE_SIZE = 50;

    private final EmergencyAlertRepository emergencyAlertRepository;
    private final EmergencyContactRepository emergencyContactRepository;
    private final SharingPermissionService sharingPermissionService;
    private final SystemLogService systemLogService;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional(readOnly = true)
    public ContactAlertsListResponse getAlerts(User contactUser, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        List<LinkedStudentResponse> linkedStudents = emergencyContactRepository
                .findActiveByUserId(contactUser.getUserId()).stream()
                .map(LinkedStudentResponse::from)
                .toList();

        Page<EmergencyAlert> alertPage = emergencyAlertRepository
                .findAllByContactUserIdWithDetails(contactUser.getUserId(), PageRequest.of(safePage, safeSize));

        LocalDateTime now = LocalDateTime.now();
        List<ContactAlertSummaryResponse> activeAlerts = new ArrayList<>();
        List<ContactAlertSummaryResponse> pastAlerts = new ArrayList<>();

        for (EmergencyAlert alert : alertPage.getContent()) {
            ContactAlertSummaryResponse summary = toSummary(alert, now);
            if (summary.isClosed()) {
                pastAlerts.add(summary);
            } else {
                activeAlerts.add(summary);
            }
        }

        return ContactAlertsListResponse.builder()
                .linkedStudents(linkedStudents)
                .activeAlerts(activeAlerts)
                .pastAlerts(pastAlerts)
                .page(safePage)
                .size(safeSize)
                .totalElements(alertPage.getTotalElements())
                .build();
    }

    @Override
    @Transactional
    public ContactAlertDetailResponse getAlertDetail(User contactUser, Integer alertId) {
        EmergencyAlert alert = findOwnedAlert(contactUser, alertId, "VIEW_CONTACT_ALERT");

        LocalDateTime now = LocalDateTime.now();
        if (alert.getRecipientAck() == null && !isAlertTerminal(alert)) {
            if (alert.getSentAt() == null) {
                alert.setSentAt(now);
                if (alert.getExpiresAt() != null && !alert.getExpiresAt().isAfter(now)) {
                    alert.setExpiresAt(now.plusMinutes(15));
                }
                if (alert.getDeliveryStatus() == DeliveryStatus.PENDING) {
                    alert.setDeliveryStatus(DeliveryStatus.DELIVERED);
                }
            }
            LocalDateTime ackTime = now.isBefore(alert.getSentAt()) ? alert.getSentAt() : now;
            alert.setRecipientAck(ackTime);
            emergencyAlertRepository.save(alert);
        }

        return toDetail(alert, now);
    }

    @Override
    @Transactional
    public ContactAlertDetailResponse respond(User contactUser, Integer alertId, ContactAlertResponseAction action) {
        EmergencyAlert alert = findOwnedAlert(contactUser, alertId, "RESPOND_CONTACT_ALERT");

        if (isAlertTerminal(alert)) {
            throw new AppException(ErrorCode.EVENT_ALREADY_CLOSED);
        }

        LocalDateTime now = LocalDateTime.now();
        if (alert.getSentAt() == null) {
            alert.setSentAt(now);
            if (alert.getExpiresAt() != null && !alert.getExpiresAt().isAfter(now)) {
                alert.setExpiresAt(now.plusMinutes(15));
            }
            if (alert.getDeliveryStatus() == DeliveryStatus.PENDING) {
                alert.setDeliveryStatus(DeliveryStatus.DELIVERED);
            }
        }
        if (alert.getRecipientAck() == null) {
            LocalDateTime ackTime = now.isBefore(alert.getSentAt()) ? alert.getSentAt() : now;
            alert.setRecipientAck(ackTime);
        }

        switch (action) {
            case CAN_HELP -> alert.setCanHelp(true);
            case CANNOT_HELP -> alert.setCanHelp(false);
            case ACKNOWLEDGED -> {
                // Chỉ đặt recipientAck nếu chưa có, không đặt canHelp
            }
        }

        EmergencyAlert saved = emergencyAlertRepository.saveAndFlush(alert);
        systemLogService.log(
                contactUser,
                "CONTACT_ALERT_RESPOND",
                "Emergency_Alerts",
                saved.getAlertId(),
                LogResult.SUCCESS,
                "action=" + action
        );

        if (action == ContactAlertResponseAction.CAN_HELP || action == ContactAlertResponseAction.CANNOT_HELP) {
            Integer studentUserId = saved.getRequest().getStudent().getStudentId();
            eventPublisher.publishEvent(new ContactAlertRespondedEvent(
                    saved.getAlertId(),
                    saved.getRequest().getRequestId(),
                    studentUserId
            ));
        }

        return toDetail(saved, now);
    }

    private EmergencyAlert findOwnedAlert(User contactUser, Integer alertId, String logAction) {
        EmergencyAlert alert = emergencyAlertRepository.findByIdWithDetails(alertId)
                .orElseThrow(() -> new AppException(ErrorCode.REQUEST_NOT_FOUND, "Không tìm thấy cảnh báo khẩn cấp"));

        EmergencyContact contact = alert.getContact();
        Integer ownerUserId = (contact != null && contact.getUser() != null) ? contact.getUser().getUserId() : null;
        if (!Objects.equals(ownerUserId, contactUser.getUserId())) {
            systemLogService.log(
                    contactUser,
                    logAction,
                    "Emergency_Alerts",
                    alertId,
                    LogResult.DENIED,
                    "Không có quyền truy cập cảnh báo của người liên hệ khác"
            );
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        return alert;
    }

    private boolean isAlertTerminal(EmergencyAlert alert) {
        RequestStatus reqStatus = alert.getRequest().getStatus();
        DeliveryStatus delStatus = alert.getDeliveryStatus();
        return reqStatus == RequestStatus.CLOSED
                || delStatus == DeliveryStatus.CANCELLED
                || delStatus == DeliveryStatus.BLOCKED;
    }

    private boolean computeNoResponse(EmergencyAlert alert, LocalDateTime now) {
        return !isAlertTerminal(alert)
                && alert.getSentAt() != null
                && alert.getRecipientAck() == null
                && !alert.getSentAt().plusMinutes(NO_RESPONSE_MINUTES).isAfter(now);
    }

    private String computeStatusText(EmergencyAlert alert, boolean isClosed, boolean isNoResponse) {
        if (alert.getDeliveryStatus() == DeliveryStatus.CANCELLED) return "Đã thu hồi quyền";
        if (alert.getDeliveryStatus() == DeliveryStatus.BLOCKED) return "Bị chặn chia sẻ";
        if (isClosed) return "Đã kết thúc";
        if (Boolean.TRUE.equals(alert.getCanHelp())) return "Có thể hỗ trợ";
        if (Boolean.FALSE.equals(alert.getCanHelp())) return "Không thể hỗ trợ";
        if (alert.getRecipientAck() != null) return "Đã xác nhận";
        if (isNoResponse) return "Chưa phản hồi";
        return "Đang chờ phản hồi";
    }

    private ContactAlertSummaryResponse toSummary(EmergencyAlert alert, LocalDateTime now) {
        SupportRequest req = alert.getRequest();
        boolean isClosed = isAlertTerminal(alert);
        boolean isNoResponse = computeNoResponse(alert, now);
        return ContactAlertSummaryResponse.builder()
                .alertId(alert.getAlertId())
                .requestCode(req.getRequestCode())
                .studentName(req.getStudent().getFullName())
                .triggeredAt(req.getTriggeredAt() != null ? req.getTriggeredAt() : req.getCreatedAt())
                .sentAt(alert.getSentAt())
                .deliveryStatus(alert.getDeliveryStatus())
                .isClosed(isClosed)
                .isNoResponse(isNoResponse)
                .recipientAck(alert.getRecipientAck())
                .canHelp(alert.getCanHelp())
                .statusText(computeStatusText(alert, isClosed, isNoResponse))
                .build();
    }

    private ContactAlertDetailResponse toDetail(EmergencyAlert alert, LocalDateTime now) {
        SupportRequest req = alert.getRequest();
        boolean isClosed = isAlertTerminal(alert);
        boolean isNoResponse = computeNoResponse(alert, now);

        boolean allowLocation = sharingPermissionService.canReceiveAlerts(alert.getContact());
        Double lat = allowLocation ? req.getLatitude() : null;
        Double lng = allowLocation ? req.getLongitude() : null;
        String counselorName = req.getAssignedTo() != null
                ? req.getAssignedTo().getFullName()
                : "Chuyên viên trực";

        return ContactAlertDetailResponse.builder()
                .alertId(alert.getAlertId())
                .requestCode(req.getRequestCode())
                .studentName(req.getStudent().getFullName())
                .counselorInCharge(counselorName)
                .triggeredAt(req.getTriggeredAt() != null ? req.getTriggeredAt() : req.getCreatedAt())
                .sentAt(alert.getSentAt())
                .deliveryStatus(alert.getDeliveryStatus())
                .isClosed(isClosed)
                .isNoResponse(isNoResponse)
                .recipientAck(alert.getRecipientAck())
                .canHelp(alert.getCanHelp())
                .statusText(computeStatusText(alert, isClosed, isNoResponse))
                .latitude(lat)
                .longitude(lng)
                .build();
    }
}
