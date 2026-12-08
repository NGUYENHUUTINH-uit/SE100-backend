package com.se100.se100backend.service.impl;

import com.se100.se100backend.config.TimeConfig;
import com.se100.se100backend.entity.DutyShift;
import com.se100.se100backend.entity.Notification;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.SchedulerLockService;
import com.se100.se100backend.service.SosEscalationService;
import com.se100.se100backend.service.StaffPushService;
import com.se100.se100backend.service.SystemLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@ConditionalOnProperty(name = "app.sos.escalation.enabled", havingValue = "true", matchIfMissing = true)
public class SosEscalationServiceImpl implements SosEscalationService {

    static final String ACTION_BACKUP_NOTIFIED = "SYSTEM_SOS_BACKUP_NOTIFIED";
    static final String ACTION_OVERDUE_ESCALATED = "SYSTEM_SOS_OVERDUE_ESCALATED";
    static final long LOCK_KEY_BACKUP_ESCALATION = 100_001L;
    static final long LOCK_KEY_OVERDUE_ESCALATION = 100_002L;
    /** SOS chưa ai nhận: NEED_RECONTACT xảy ra khi báo người liên hệ thất bại hoặc chuyên viên bị khóa, vẫn phải leo thang. */
    static final Set<RequestStatus> UNCLAIMED_SOS_STATUSES = EnumSet.of(RequestStatus.PENDING, RequestStatus.NEED_RECONTACT);

    private final SupportRequestRepository supportRequestRepository;
    private final DutyShiftRepository dutyShiftRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;
    private final SystemConfigRepository systemConfigRepository;
    private final SystemLogService systemLogService;
    private final StaffPushService staffPushService;
    private final SchedulerLockService schedulerLockService;
    private final Clock clock;

    public SosEscalationServiceImpl(
            SupportRequestRepository supportRequestRepository,
            DutyShiftRepository dutyShiftRepository,
            UserRepository userRepository,
            NotificationRepository notificationRepository,
            SystemConfigRepository systemConfigRepository,
            SystemLogService systemLogService,
            StaffPushService staffPushService
    ) {
        this(supportRequestRepository, dutyShiftRepository, userRepository, notificationRepository,
                systemConfigRepository, systemLogService, staffPushService, Clock.system(TimeConfig.DEFAULT_ZONE), null);
    }

    public SosEscalationServiceImpl(
            SupportRequestRepository supportRequestRepository,
            DutyShiftRepository dutyShiftRepository,
            UserRepository userRepository,
            NotificationRepository notificationRepository,
            SystemConfigRepository systemConfigRepository,
            SystemLogService systemLogService,
            StaffPushService staffPushService,
            Clock clock
    ) {
        this(supportRequestRepository, dutyShiftRepository, userRepository, notificationRepository,
                systemConfigRepository, systemLogService, staffPushService, clock, null);
    }

    @Autowired
    public SosEscalationServiceImpl(
            SupportRequestRepository supportRequestRepository,
            DutyShiftRepository dutyShiftRepository,
            UserRepository userRepository,
            NotificationRepository notificationRepository,
            SystemConfigRepository systemConfigRepository,
            SystemLogService systemLogService,
            StaffPushService staffPushService,
            Clock clock,
            SchedulerLockService schedulerLockService
    ) {
        this.supportRequestRepository = supportRequestRepository;
        this.dutyShiftRepository = dutyShiftRepository;
        this.userRepository = userRepository;
        this.notificationRepository = notificationRepository;
        this.systemConfigRepository = systemConfigRepository;
        this.systemLogService = systemLogService;
        this.staffPushService = staffPushService;
        this.clock = clock != null ? clock : Clock.system(TimeConfig.DEFAULT_ZONE);
        this.schedulerLockService = schedulerLockService;
    }

    @Override
    @Scheduled(fixedDelayString = "${app.sos.escalation-check-interval-ms:20000}")
    @Transactional
    public int notifyBackupForUnacknowledged() {
        if (schedulerLockService != null && !schedulerLockService.tryAcquireTransactionLock(LOCK_KEY_BACKUP_ESCALATION)) {
            log.debug("Bỏ qua quét backup escalation vì node khác đang giữ khóa");
            return 0;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        int minutes = systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)
                .map(c -> CounselorSosServiceImpl.positiveOr(c.getBackupEscalationMinutes(), CounselorSosServiceImpl.DEFAULT_BACKUP_MINUTES))
                .orElse(CounselorSosServiceImpl.DEFAULT_BACKUP_MINUTES);
        List<Integer> dueIds = supportRequestRepository.findIdsDueForBackupEscalation(
                RequestSource.STUDENT_SOS, UNCLAIMED_SOS_STATUSES, now.minusMinutes(minutes));
        int notified = 0;
        for (Integer id : dueIds) {
            // Khóa rồi kiểm tra lại: có thể vừa được tiếp nhận giữa lúc quét và lúc khóa
            SupportRequest request = supportRequestRepository.findByIdForUpdate(id).orElse(null);
            if (request == null || !isUnclaimed(request) || request.getBackupNotifiedAt() != null) {
                continue;
            }
            List<DutyShift> coveringShifts = dutyShiftRepository.findCovering(now);
            if (Boolean.TRUE.equals(request.getIsOutOfHours()) && request.getShift() == null && coveringShifts.isEmpty()) {
                continue;
            }
            if (request.getShift() == null && !coveringShifts.isEmpty()) {
                request.setShift(coveringShifts.getFirst());
            }
            List<User> recipients = backupRecipients(request, coveringShifts);
            request.setBackupNotifiedAt(now);
            supportRequestRepository.save(request);
            if (!recipients.isEmpty()) {
                notificationRepository.saveAll(recipients.stream().map(u -> Notification.builder()
                        .recipientUser(u)
                        .request(request)
                        .type(NotificationType.BACKUP_ESCALATION)
                        .title("SOS cần chuyên viên dự phòng")
                        .body("Có sự kiện SOS chưa được tiếp nhận. Mở trang chuyên viên để xử lý.")
                        .build()).toList());
                staffPushService.pushSosEscalation(recipients.stream().map(User::getUserId).toList(),
                        StaffPushService.Kind.SOS_BACKUP_ESCALATION, id);
            }
            systemLogService.log(null, ACTION_BACKUP_NOTIFIED, "SupportRequest", id, LogResult.SUCCESS,
                    "SOS " + request.getRequestCode() + " quá " + minutes + " phút chưa tiếp nhận, đã báo "
                    + recipients.size() + " chuyên viên dự phòng");
            notified++;
        }
        if (notified > 0) {
            log.warn("Đã báo dự phòng cho {} sự kiện SOS chưa được tiếp nhận", notified);
        }
        return notified;
    }

    @Override
    @Scheduled(fixedDelayString = "${app.sos.escalation-check-interval-ms:20000}")
    @Transactional
    public int escalateOverdueToSupervisor() {
        if (schedulerLockService != null && !schedulerLockService.tryAcquireTransactionLock(LOCK_KEY_OVERDUE_ESCALATION)) {
            log.debug("Bỏ qua quét overdue escalation vì node khác đang giữ khóa");
            return 0;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        int minutes = systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)
                .map(c -> CounselorSosServiceImpl.positiveOr(c.getOverdueMinutes(), CounselorSosServiceImpl.DEFAULT_OVERDUE_MINUTES))
                .orElse(CounselorSosServiceImpl.DEFAULT_OVERDUE_MINUTES);
        List<Integer> dueIds = supportRequestRepository.findIdsDueForOverdueEscalation(
                RequestSource.STUDENT_SOS, UNCLAIMED_SOS_STATUSES, now.minusMinutes(minutes));
        int escalated = 0;
        for (Integer id : dueIds) {
            SupportRequest request = supportRequestRepository.findByIdForUpdate(id).orElse(null);
            // ck_req_escalation_order: phải báo dự phòng trước rồi mới leo thang
            if (request == null || !isUnclaimed(request)
                    || request.getBackupNotifiedAt() == null || request.getEscalatedToSupervisorAt() != null) {
                continue;
            }
            List<DutyShift> coveringShifts = dutyShiftRepository.findCovering(now);
            if (Boolean.TRUE.equals(request.getIsOutOfHours()) && request.getShift() == null && coveringShifts.isEmpty()) {
                continue;
            }
            List<User> recipients = supervisorRecipients(request, coveringShifts);
            request.setEscalatedToSupervisorAt(now);
            request.setStatus(RequestStatus.OVERDUE);
            supportRequestRepository.save(request);
            if (!recipients.isEmpty()) {
                notificationRepository.saveAll(recipients.stream().map(u -> Notification.builder()
                        .recipientUser(u)
                        .request(request)
                        .type(NotificationType.OVERDUE_ESCALATION)
                        .title("SOS quá hạn tiếp nhận")
                        .body("Có sự kiện SOS chưa được tiếp nhận. Mở trang chuyên viên để xử lý.")
                        .build()).toList());
                staffPushService.pushSosEscalation(recipients.stream().map(User::getUserId).toList(),
                        StaffPushService.Kind.SOS_OVERDUE_ESCALATION, id);
            }
            systemLogService.log(null, ACTION_OVERDUE_ESCALATED, "SupportRequest", id, LogResult.SUCCESS,
                    "SOS " + request.getRequestCode() + " quá " + minutes + " phút chưa tiếp nhận, đã báo "
                    + recipients.size() + " người giám sát");
            escalated++;
        }
        if (escalated > 0) {
            log.warn("Đã leo thang giám sát {} sự kiện SOS quá hạn", escalated);
        }
        return escalated;
    }

    private static boolean isUnclaimed(SupportRequest request) {
        return UNCLAIMED_SOS_STATUSES.contains(request.getStatus()) && request.getAssignedTo() == null;
    }

    /** Đầu mối leo thang của ca; chưa xếp ca hoặc người đó bị khóa/ngừng hoạt động thì fallback sang mọi ADMIN đang ACTIVE */
    private List<User> supervisorRecipients(SupportRequest request, List<DutyShift> coveringShifts) {
        DutyShift shift = request.getShift() != null
                ? request.getShift()
                : (coveringShifts.isEmpty() ? null : coveringShifts.getFirst());
        if (shift != null && isUserActive(shift.getEscalationContact())) {
            return List.of(shift.getEscalationContact());
        }
        return userRepository.findActiveByRoleAndStatus(UserRole.ADMIN, UserStatus.ACTIVE);
    }

    /** Dự phòng của ca trực hiện tại; chưa xếp ca hoặc dự phòng bị khóa thì fallback sang mọi chuyên viên ACTIVE */
    private List<User> backupRecipients(SupportRequest request, List<DutyShift> coveringShifts) {
        DutyShift shift = request.getShift() != null
                ? request.getShift()
                : (coveringShifts.isEmpty() ? null : coveringShifts.getFirst());
        if (shift != null && shift.getBackupCounselor() != null && isUserActive(shift.getBackupCounselor().getUser())) {
            return List.of(shift.getBackupCounselor().getUser());
        }
        return userRepository.findActiveByRoleAndStatus(UserRole.COUNSELOR, UserStatus.ACTIVE);
    }

    private static boolean isUserActive(User user) {
        return user != null && user.isActive();
    }
}
