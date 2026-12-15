package com.se100.se100backend.service.impl;

import com.se100.se100backend.config.TimeConfig;
import com.se100.se100backend.dto.LinkedStudentResponse;
import com.se100.se100backend.dto.contact.ContactAlertDetailResponse;
import com.se100.se100backend.dto.contact.ContactAlertSummaryResponse;
import com.se100.se100backend.dto.contact.ContactAlertsListResponse;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.DutyShift;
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
import com.se100.se100backend.repository.DutyShiftRepository;
import com.se100.se100backend.repository.EmergencyAlertRepository;
import com.se100.se100backend.repository.EmergencyContactRepository;
import com.se100.se100backend.repository.SystemConfigRepository;
import com.se100.se100backend.service.ContactAlertService;
import com.se100.se100backend.service.SharingPermissionService;
import com.se100.se100backend.service.SystemLogService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class ContactAlertServiceImpl implements ContactAlertService {

    private static final int DEFAULT_CONTACT_RESPONSE_DEADLINE_MINUTES = 15;
    private static final int MAX_PAGE_SIZE = 50;

    static final String PHONE_SOURCE_ASSIGNED_COUNSELOR = "ASSIGNED_COUNSELOR";
    static final String PHONE_SOURCE_ON_DUTY_PRIMARY = "ON_DUTY_PRIMARY";
    static final String PHONE_SOURCE_SCHOOL_HOTLINE = "SCHOOL_HOTLINE";
    static final String PHONE_SOURCE_EMERGENCY_FALLBACK = "EMERGENCY_FALLBACK";

    private final EmergencyAlertRepository emergencyAlertRepository;
    private final EmergencyContactRepository emergencyContactRepository;
    private final SharingPermissionService sharingPermissionService;
    private final SystemLogService systemLogService;
    private final ApplicationEventPublisher eventPublisher;
    private final DutyShiftRepository dutyShiftRepository;
    private final SystemConfigRepository systemConfigRepository;
    private final Clock clock;

    public ContactAlertServiceImpl(
            EmergencyAlertRepository emergencyAlertRepository,
            EmergencyContactRepository emergencyContactRepository,
            SharingPermissionService sharingPermissionService,
            SystemLogService systemLogService,
            ApplicationEventPublisher eventPublisher
    ) {
        this(emergencyAlertRepository, emergencyContactRepository, sharingPermissionService,
                systemLogService, eventPublisher, null, null, Clock.system(TimeConfig.DEFAULT_ZONE));
    }

    @Autowired
    public ContactAlertServiceImpl(
            EmergencyAlertRepository emergencyAlertRepository,
            EmergencyContactRepository emergencyContactRepository,
            SharingPermissionService sharingPermissionService,
            SystemLogService systemLogService,
            ApplicationEventPublisher eventPublisher,
            DutyShiftRepository dutyShiftRepository,
            SystemConfigRepository systemConfigRepository,
            Clock clock
    ) {
        this.emergencyAlertRepository = emergencyAlertRepository;
        this.emergencyContactRepository = emergencyContactRepository;
        this.sharingPermissionService = sharingPermissionService;
        this.systemLogService = systemLogService;
        this.eventPublisher = eventPublisher;
        this.dutyShiftRepository = dutyShiftRepository;
        this.systemConfigRepository = systemConfigRepository;
        this.clock = clock != null ? clock : Clock.system(TimeConfig.DEFAULT_ZONE);
    }

    private Clock effectiveClock() {
        return clock != null ? clock : Clock.system(TimeConfig.DEFAULT_ZONE);
    }

    private record CallRouting(
            String counselorInCharge,
            String counselorPhone,
            String phoneSource,
            boolean counselorAssigned
    ) {}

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

        LocalDateTime now = LocalDateTime.now(effectiveClock());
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
    @Transactional(readOnly = true)
    public ContactAlertDetailResponse getAlertDetail(User contactUser, Integer alertId) {
        EmergencyAlert alert = findOwnedAlert(contactUser, alertId, "VIEW_CONTACT_ALERT");
        LocalDateTime now = LocalDateTime.now(effectiveClock());
        return toDetail(alert, now);
    }

    @Override
    @Transactional
    public ContactAlertDetailResponse respond(User contactUser, Integer alertId, ContactAlertResponseAction action) {
        EmergencyAlert alert = findOwnedAlert(contactUser, alertId, "RESPOND_CONTACT_ALERT");

        if (isAlertTerminal(alert)) {
            throw new AppException(ErrorCode.EVENT_ALREADY_CLOSED);
        }
        if (!canPromoteToDelivered(alert)) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Quyền nhận cảnh báo đã bị thu hồi hoặc chưa xác minh");
        }

        int deadlineMinutes = resolveContactResponseDeadlineMinutes();
        LocalDateTime now = LocalDateTime.now(effectiveClock());
        promoteDeliveredIfNeeded(alert, now, deadlineMinutes);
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

    /** Số nội bộ ngắn (vd. 123) không gọi được từ máy người liên hệ ngoài trường; cần số đầy đủ >= 9 chữ số. */
    static boolean isDialableFromOutside(String phone) {
        return StringUtils.hasText(phone) && phone.replaceAll("\\D", "").length() >= 9;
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

    private boolean canPromoteToDelivered(EmergencyAlert alert) {
        DeliveryStatus status = alert.getDeliveryStatus();
        if (status == DeliveryStatus.DELIVERED) {
            return true;
        }
        if (status != DeliveryStatus.PENDING && status != DeliveryStatus.FAILED) {
            return false;
        }
        return alert.getContact() == null || sharingPermissionService.canReceiveAlerts(alert.getContact());
    }

    private static void promoteDeliveredIfNeeded(EmergencyAlert alert, LocalDateTime now, int deadlineMinutes) {
        if (alert.getSentAt() == null) {
            alert.setSentAt(now);
        }
        if (alert.getExpiresAt() != null && !alert.getExpiresAt().isAfter(alert.getSentAt())) {
            alert.setExpiresAt(alert.getSentAt().plusMinutes(deadlineMinutes));
        }
        if (alert.getDeliveryStatus() == DeliveryStatus.PENDING || alert.getDeliveryStatus() == DeliveryStatus.FAILED) {
            alert.setDeliveryStatus(DeliveryStatus.DELIVERED);
        }
    }

    private int resolveContactResponseDeadlineMinutes() {
        if (systemConfigRepository == null) {
            return DEFAULT_CONTACT_RESPONSE_DEADLINE_MINUTES;
        }
        return systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)
                .map(com.se100.se100backend.entity.SystemConfig::getContactResponseDeadlineMinutes)
                .filter(m -> m > 0)
                .orElse(DEFAULT_CONTACT_RESPONSE_DEADLINE_MINUTES);
    }

    private boolean computeNoResponse(EmergencyAlert alert, LocalDateTime now) {
        int deadlineMinutes = resolveContactResponseDeadlineMinutes();
        return !isAlertTerminal(alert)
                && alert.getSentAt() != null
                && alert.getRecipientAck() == null
                && !alert.getSentAt().plusMinutes(deadlineMinutes).isAfter(now);
    }

    private String computeStatusText(EmergencyAlert alert, boolean isClosed, boolean isNoResponse) {
        if (alert.getDeliveryStatus() == DeliveryStatus.CANCELLED) return "Đã thu hồi quyền";
        if (alert.getDeliveryStatus() == DeliveryStatus.BLOCKED) return "Bị chặn chia sẻ";
        if (Boolean.TRUE.equals(alert.getRequest().getIsFalseSos())) return "Đính chính: bấm nhầm (đã an toàn)";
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
        boolean isFalseSos = Boolean.TRUE.equals(req.getIsFalseSos());

        boolean allowLocation = sharingPermissionService.canReceiveAlerts(alert.getContact());
        Double lat = allowLocation ? req.getLatitude() : null;
        Double lng = allowLocation ? req.getLongitude() : null;
        CallRouting routing = resolveContactCallRouting(req, now);

        return ContactAlertDetailResponse.builder()
                .alertId(alert.getAlertId())
                .requestCode(req.getRequestCode())
                .studentName(req.getStudent().getFullName())
                .counselorInCharge(routing.counselorInCharge())
                .counselorPhone(routing.counselorPhone())
                .phoneSource(routing.phoneSource())
                .counselorAssigned(routing.counselorAssigned())
                .falseSos(isFalseSos)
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

    /**
     * Định tuyến số điện thoại cho nút "Gọi người phụ trách" theo 4 tầng:
     * 1) Số nội bộ chuyên viên đã tiếp nhận, 2) Số nội bộ người trực chính ca hiện hành,
     * 3) Đường dây nóng trường trong System_Config, 4) Dự phòng khẩn cấp (115).
     */
    private CallRouting resolveContactCallRouting(SupportRequest req, LocalDateTime now) {
        String counselorName = null;
        boolean counselorAssigned = false;

        Counselor assigned = req.getAssignedTo();
        if (isCounselorActive(assigned)) {
            counselorAssigned = true;
            counselorName = assigned.getFullName();
            if (isDialableFromOutside(assigned.getInternalPhone())) {
                return new CallRouting(counselorName, assigned.getInternalPhone().trim(), PHONE_SOURCE_ASSIGNED_COUNSELOR, true);
            }
        }

        DutyShift currentShift = resolveCoveringShift(req, now);
        Counselor primaryOnDuty = currentShift != null ? currentShift.getPrimaryCounselor() : null;
        if (isCounselorActive(primaryOnDuty)) {
            if (counselorName == null) {
                counselorName = primaryOnDuty.getFullName() + " (trực ca)";
            }
            if (isDialableFromOutside(primaryOnDuty.getInternalPhone())) {
                return new CallRouting(counselorName, primaryOnDuty.getInternalPhone().trim(), PHONE_SOURCE_ON_DUTY_PRIMARY, counselorAssigned);
            }
        }

        String hotline = systemConfigRepository != null
                ? systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)
                .map(c -> StringUtils.hasText(c.getEmergencyPhone()) ? c.getEmergencyPhone().trim() : null)
                .orElse(null)
                : null;
        if (hotline != null) {
            return new CallRouting(
                    counselorName != null ? counselorName : "Đường dây nóng hỗ trợ tâm lý",
                    hotline,
                    PHONE_SOURCE_SCHOOL_HOTLINE,
                    counselorAssigned
            );
        }

        return new CallRouting(
                counselorName != null ? counselorName : "Chuyên viên trực",
                null,
                PHONE_SOURCE_EMERGENCY_FALLBACK,
                counselorAssigned
        );
    }

    private DutyShift resolveCoveringShift(SupportRequest req, LocalDateTime now) {
        DutyShift reqShift = req.getShift();
        if (reqShift != null && !now.isBefore(reqShift.getStartTime()) && now.isBefore(reqShift.getEndTime())) {
            return reqShift;
        }
        if (dutyShiftRepository == null) {
            return null;
        }
        List<DutyShift> covering = dutyShiftRepository.findCovering(now);
        return (covering == null || covering.isEmpty()) ? null : covering.getFirst();
    }

    private static boolean isCounselorActive(Counselor counselor) {
        return counselor != null && (counselor.getUser() == null || counselor.getUser().isActive());
    }
}
