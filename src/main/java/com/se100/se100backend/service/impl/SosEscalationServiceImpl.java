package com.se100.se100backend.service.impl;

import com.se100.se100backend.entity.DutyShift;
import com.se100.se100backend.entity.Notification;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.SosEscalationService;
import com.se100.se100backend.service.StaffPushService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@ConditionalOnProperty(name = "app.sos.escalation.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class SosEscalationServiceImpl implements SosEscalationService {

    static final String ACTION_BACKUP_NOTIFIED = "SYSTEM_SOS_BACKUP_NOTIFIED";
    static final String ACTION_OVERDUE_ESCALATED = "SYSTEM_SOS_OVERDUE_ESCALATED";

    private final SupportRequestRepository supportRequestRepository;
    private final DutyShiftRepository dutyShiftRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;
    private final SystemConfigRepository systemConfigRepository;
    private final SystemLogService systemLogService;
    private final StaffPushService staffPushService;

    @Override
    @Scheduled(fixedDelayString = "${app.sos.escalation-check-interval-ms:20000}")
    @Transactional
    public int notifyBackupForUnacknowledged() {
        LocalDateTime now = LocalDateTime.now();
        int minutes = systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)
                .map(c -> CounselorSosServiceImpl.positiveOr(c.getBackupEscalationMinutes(), CounselorSosServiceImpl.DEFAULT_BACKUP_MINUTES))
                .orElse(CounselorSosServiceImpl.DEFAULT_BACKUP_MINUTES);
        List<Integer> dueIds = supportRequestRepository.findIdsDueForBackupEscalation(
                RequestSource.STUDENT_SOS, RequestStatus.PENDING, now.minusMinutes(minutes));
        int notified = 0;
        for (Integer id : dueIds) {
            // Khóa rồi kiểm tra lại: có thể vừa được tiếp nhận giữa lúc quét và lúc khóa
            SupportRequest request = supportRequestRepository.findByIdForUpdate(id).orElse(null);
            if (request == null || request.getStatus() != RequestStatus.PENDING || request.getBackupNotifiedAt() != null) {
                continue;
            }
            List<User> recipients = backupRecipients(now);
            request.setBackupNotifiedAt(now);
            if (request.getShift() == null) {
                dutyShiftRepository.findCovering(now).stream().findFirst().ifPresent(request::setShift);
            }
            supportRequestRepository.save(request);
            notificationRepository.saveAll(recipients.stream().map(u -> Notification.builder()
                    .recipientUser(u)
                    .request(request)
                    .type(NotificationType.BACKUP_ESCALATION)
                    .build()).toList());
            systemLogService.log(null, ACTION_BACKUP_NOTIFIED, "SupportRequest", id, LogResult.SUCCESS,
                    "SOS " + request.getRequestCode() + " quá " + minutes + " phút chưa tiếp nhận, đã báo "
                    + recipients.size() + " chuyên viên dự phòng");
            staffPushService.pushSosEscalation(recipients.stream().map(User::getUserId).toList(),
                    StaffPushService.Kind.SOS_BACKUP_ESCALATION, id);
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
        LocalDateTime now = LocalDateTime.now();
        int minutes = systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)
                .map(c -> CounselorSosServiceImpl.positiveOr(c.getOverdueMinutes(), CounselorSosServiceImpl.DEFAULT_OVERDUE_MINUTES))
                .orElse(CounselorSosServiceImpl.DEFAULT_OVERDUE_MINUTES);
        List<Integer> dueIds = supportRequestRepository.findIdsDueForOverdueEscalation(
                RequestSource.STUDENT_SOS, RequestStatus.PENDING, now.minusMinutes(minutes));
        int escalated = 0;
        for (Integer id : dueIds) {
            SupportRequest request = supportRequestRepository.findByIdForUpdate(id).orElse(null);
            // ck_req_escalation_order: phải báo dự phòng trước rồi mới leo thang
            if (request == null || request.getStatus() != RequestStatus.PENDING
                    || request.getBackupNotifiedAt() == null || request.getEscalatedToSupervisorAt() != null) {
                continue;
            }
            List<User> recipients = supervisorRecipients(request, now);
            request.setEscalatedToSupervisorAt(now);
            request.setStatus(RequestStatus.OVERDUE);
            supportRequestRepository.save(request);
            notificationRepository.saveAll(recipients.stream().map(u -> Notification.builder()
                    .recipientUser(u)
                    .request(request)
                    .type(NotificationType.OVERDUE_ESCALATION)
                    .build()).toList());
            systemLogService.log(null, ACTION_OVERDUE_ESCALATED, "SupportRequest", id, LogResult.SUCCESS,
                    "SOS " + request.getRequestCode() + " quá " + minutes + " phút chưa tiếp nhận, đã báo "
                    + recipients.size() + " người giám sát");
            staffPushService.pushSosEscalation(recipients.stream().map(User::getUserId).toList(),
                    StaffPushService.Kind.SOS_OVERDUE_ESCALATION, id);
            escalated++;
        }
        if (escalated > 0) {
            log.warn("Đã leo thang giám sát {} sự kiện SOS quá hạn", escalated);
        }
        return escalated;
    }

    /** Đầu mối leo thang của ca; chưa xếp ca hoặc ca chưa có đầu mối thì báo mọi quản trị viên đang hoạt động */
    private List<User> supervisorRecipients(SupportRequest request, LocalDateTime now) {
        DutyShift shift = request.getShift() != null ? request.getShift()
                : dutyShiftRepository.findCovering(now).stream().findFirst().orElse(null);
        if (shift != null && shift.getEscalationContact() != null) {
            return List.of(shift.getEscalationContact());
        }
        return userRepository.findActiveByRoleAndStatus(UserRole.ADMIN, UserStatus.ACTIVE);
    }

    /** Dự phòng của ca trực hiện tại; chưa xếp ca thì báo mọi chuyên viên đang hoạt động để không lọt SOS */
    private List<User> backupRecipients(LocalDateTime now) {
        return dutyShiftRepository.findCovering(now).stream().findFirst()
                .map(DutyShift::getBackupCounselor)
                .map(c -> List.of(c.getUser()))
                .orElseGet(() -> userRepository.findActiveByRoleAndStatus(UserRole.COUNSELOR, UserStatus.ACTIVE));
    }
}
