package com.se100.se100backend.service.impl;

import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.StaffPushService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SosEscalationServiceImplTest {

    private SupportRequestRepository supportRequestRepository;
    private DutyShiftRepository dutyShiftRepository;
    private UserRepository userRepository;
    private NotificationRepository notificationRepository;
    private SystemLogService systemLogService;
    private StaffPushService staffPushService;
    private SosEscalationServiceImpl service;
    private SupportRequest sos;

    @BeforeEach
    void setUp() {
        supportRequestRepository = mock(SupportRequestRepository.class);
        dutyShiftRepository = mock(DutyShiftRepository.class);
        userRepository = mock(UserRepository.class);
        notificationRepository = mock(NotificationRepository.class);
        SystemConfigRepository systemConfigRepository = mock(SystemConfigRepository.class);
        systemLogService = mock(SystemLogService.class);
        staffPushService = mock(StaffPushService.class);
        service = new SosEscalationServiceImpl(supportRequestRepository, dutyShiftRepository, userRepository,
                notificationRepository, systemConfigRepository, systemLogService, staffPushService);
        when(systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID))
                .thenReturn(Optional.of(SystemConfig.builder().backupEscalationMinutes(3).overdueMinutes(8).build()));

        sos = SupportRequest.builder().requestId(5).requestCode("SOS-1").source(RequestSource.STUDENT_SOS)
                .status(RequestStatus.PENDING).build();
        when(supportRequestRepository.findIdsDueForBackupEscalation(eq(RequestSource.STUDENT_SOS), eq(SosEscalationServiceImpl.UNCLAIMED_SOS_STATUSES), any()))
                .thenReturn(List.of(5));
        when(supportRequestRepository.findByIdForUpdate(5)).thenReturn(Optional.of(sos));
    }

    @SuppressWarnings("unchecked")
    private List<Notification> savedNotifications() {
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        return captor.getValue();
    }

    @Test
    void usesThreeMinuteCutoff() {
        LocalDateTime before = LocalDateTime.now();
        service.notifyBackupForUnacknowledged();
        ArgumentCaptor<LocalDateTime> cutoff = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(supportRequestRepository).findIdsDueForBackupEscalation(any(), any(), cutoff.capture());
        assertThat(cutoff.getValue()).isBetween(before.minusMinutes(3), LocalDateTime.now().minusMinutes(3));
    }

    @Test
    void notifiesShiftBackupAndStampsEvent() {
        User backupUser = User.builder().userId(9).role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
        DutyShift shift = DutyShift.builder().shiftId(1).backupCounselor(Counselor.builder().counselorId(9).user(backupUser).build()).build();
        when(dutyShiftRepository.findCovering(any())).thenReturn(List.of(shift));

        assertThat(service.notifyBackupForUnacknowledged()).isEqualTo(1);

        assertThat(sos.getBackupNotifiedAt()).isNotNull();
        assertThat(sos.getShift()).isSameAs(shift);
        assertThat(sos.getStatus()).isEqualTo(RequestStatus.PENDING);
        List<Notification> sent = savedNotifications();
        assertThat(sent).hasSize(1);
        assertThat(sent.getFirst().getRecipientUser()).isSameAs(backupUser);
        assertThat(sent.getFirst().getType()).isEqualTo(NotificationType.BACKUP_ESCALATION);
        assertThat(sent.getFirst().getRequest()).isSameAs(sos);
        verify(systemLogService).log(isNull(), eq(SosEscalationServiceImpl.ACTION_BACKUP_NOTIFIED), any(), eq(5),
                eq(LogResult.SUCCESS), any());
        verify(staffPushService).pushSosEscalation(List.of(9), StaffPushService.Kind.SOS_BACKUP_ESCALATION, 5);
    }

    @Test
    void noShiftNotifiesAllActiveCounselors() {
        when(dutyShiftRepository.findCovering(any())).thenReturn(List.of());
        when(userRepository.findActiveByRoleAndStatus(UserRole.COUNSELOR, UserStatus.ACTIVE))
                .thenReturn(List.of(User.builder().userId(7).build(), User.builder().userId(8).build()));

        service.notifyBackupForUnacknowledged();

        assertThat(savedNotifications()).hasSize(2);
    }

    @Test
    void skipsEventAcknowledgedBeforeLock() {
        sos.setStatus(RequestStatus.ACKNOWLEDGED);

        assertThat(service.notifyBackupForUnacknowledged()).isZero();
        assertThat(sos.getBackupNotifiedAt()).isNull();
        verifyNoInteractions(notificationRepository);
    }

    @Test
    void notifiesBackupWhenUnclaimedSosWasMarkedNeedRecontact() {
        // Báo người liên hệ thất bại lúc tạo SOS chuyển trạng thái sang NEED_RECONTACT nhưng chưa ai nhận
        sos.setStatus(RequestStatus.NEED_RECONTACT);
        when(dutyShiftRepository.findCovering(any())).thenReturn(List.of());
        when(userRepository.findActiveByRoleAndStatus(UserRole.COUNSELOR, UserStatus.ACTIVE))
                .thenReturn(List.of(User.builder().userId(7).build()));

        assertThat(service.notifyBackupForUnacknowledged()).isEqualTo(1);

        assertThat(sos.getBackupNotifiedAt()).isNotNull();
        assertThat(sos.getStatus()).isEqualTo(RequestStatus.NEED_RECONTACT);
    }

    @Test
    void skipsNeedRecontactSosThatACounselorAlreadyOwns() {
        // NEED_RECONTACT do chuyên viên gọi không được: đã có người phụ trách, không leo thang
        sos.setStatus(RequestStatus.NEED_RECONTACT);
        sos.setAssignedTo(Counselor.builder().counselorId(3).build());

        assertThat(service.notifyBackupForUnacknowledged()).isZero();
        assertThat(sos.getBackupNotifiedAt()).isNull();
        verifyNoInteractions(notificationRepository, staffPushService);
    }

    // ---------- Leo thang giám sát sau 8 phút ----------

    private void dueForOverdue() {
        sos.setBackupNotifiedAt(LocalDateTime.now().minusMinutes(5));
        when(supportRequestRepository.findIdsDueForOverdueEscalation(eq(RequestSource.STUDENT_SOS), eq(SosEscalationServiceImpl.UNCLAIMED_SOS_STATUSES), any()))
                .thenReturn(List.of(5));
    }

    @Test
    void overdueUsesEightMinuteCutoff() {
        dueForOverdue();
        LocalDateTime before = LocalDateTime.now();
        service.escalateOverdueToSupervisor();
        ArgumentCaptor<LocalDateTime> cutoff = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(supportRequestRepository).findIdsDueForOverdueEscalation(any(), any(), cutoff.capture());
        assertThat(cutoff.getValue()).isBetween(before.minusMinutes(8), LocalDateTime.now().minusMinutes(8));
    }

    @Test
    void overdueNotifiesShiftEscalationContact() {
        dueForOverdue();
        User supervisor = User.builder().userId(20).role(UserRole.ADMIN).status(UserStatus.ACTIVE).build();
        sos.setShift(DutyShift.builder().shiftId(1).escalationContact(supervisor).build());

        assertThat(service.escalateOverdueToSupervisor()).isEqualTo(1);

        assertThat(sos.getStatus()).isEqualTo(RequestStatus.OVERDUE);
        assertThat(sos.getEscalatedToSupervisorAt()).isNotNull();
        List<Notification> sent = savedNotifications();
        assertThat(sent).extracting(Notification::getRecipientUser).containsExactly(supervisor);
        assertThat(sent.getFirst().getType()).isEqualTo(NotificationType.OVERDUE_ESCALATION);
        verify(staffPushService).pushSosEscalation(List.of(20), StaffPushService.Kind.SOS_OVERDUE_ESCALATION, 5);
    }

    @Test
    void overdueWithoutShiftNotifiesAdmins() {
        dueForOverdue();
        when(dutyShiftRepository.findCovering(any())).thenReturn(List.of());
        when(userRepository.findActiveByRoleAndStatus(UserRole.ADMIN, UserStatus.ACTIVE))
                .thenReturn(List.of(User.builder().userId(1).build()));

        service.escalateOverdueToSupervisor();

        assertThat(savedNotifications()).hasSize(1);
    }

    @Test
    void overdueSkipsWhenBackupNotYetNotifiedOrAcknowledged() {
        dueForOverdue();
        sos.setBackupNotifiedAt(null);
        assertThat(service.escalateOverdueToSupervisor()).isZero();

        sos.setBackupNotifiedAt(LocalDateTime.now());
        sos.setStatus(RequestStatus.ACKNOWLEDGED);
        assertThat(service.escalateOverdueToSupervisor()).isZero();
        assertThat(sos.getEscalatedToSupervisorAt()).isNull();
        verifyNoInteractions(notificationRepository, staffPushService);
    }

    @Test
    void overdueEscalatesUnclaimedNeedRecontactSos() {
        dueForOverdue();
        sos.setStatus(RequestStatus.NEED_RECONTACT);
        when(dutyShiftRepository.findCovering(any())).thenReturn(List.of());
        when(userRepository.findActiveByRoleAndStatus(UserRole.ADMIN, UserStatus.ACTIVE))
                .thenReturn(List.of(User.builder().userId(1).build()));

        assertThat(service.escalateOverdueToSupervisor()).isEqualTo(1);

        assertThat(sos.getStatus()).isEqualTo(RequestStatus.OVERDUE);
        assertThat(sos.getEscalatedToSupervisorAt()).isNotNull();
    }

    @Test
    void skipsOutOfHoursSosWhenNoNightShiftCovering() {
        sos.setIsOutOfHours(true);
        sos.setShift(null);
        when(dutyShiftRepository.findCovering(any())).thenReturn(List.of());

        assertThat(service.notifyBackupForUnacknowledged()).isZero();
        assertThat(sos.getBackupNotifiedAt()).isNull();
        verifyNoInteractions(notificationRepository, staffPushService);
    }

    @Test
    void escalatesOutOfHoursSosWhenNightShiftIsCovering() {
        sos.setIsOutOfHours(true);
        User nightBackup = User.builder().userId(19).role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
        DutyShift nightShift = DutyShift.builder().shiftId(99)
                .backupCounselor(Counselor.builder().counselorId(19).user(nightBackup).build()).build();
        sos.setShift(nightShift);
        when(dutyShiftRepository.findCovering(any())).thenReturn(List.of(nightShift));

        assertThat(service.notifyBackupForUnacknowledged()).isEqualTo(1);
        verify(staffPushService).pushSosEscalation(List.of(19), StaffPushService.Kind.SOS_BACKUP_ESCALATION, 5);
    }

    @Test
    void lockedShiftBackupAndSupervisorFallBackToActivePool() {
        User lockedBackup = User.builder().userId(9).role(UserRole.COUNSELOR).status(UserStatus.LOCKED).build();
        User activeColleague = User.builder().userId(10).role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
        User lockedSupervisor = User.builder().userId(20).role(UserRole.ADMIN).status(UserStatus.LOCKED).build();
        User activeAdmin = User.builder().userId(1).role(UserRole.ADMIN).status(UserStatus.ACTIVE).build();

        DutyShift shift = DutyShift.builder().shiftId(1)
                .backupCounselor(Counselor.builder().counselorId(9).user(lockedBackup).build())
                .escalationContact(lockedSupervisor)
                .build();
        when(dutyShiftRepository.findCovering(any())).thenReturn(List.of(shift));
        when(userRepository.findActiveByRoleAndStatus(UserRole.COUNSELOR, UserStatus.ACTIVE))
                .thenReturn(List.of(activeColleague));
        when(userRepository.findActiveByRoleAndStatus(UserRole.ADMIN, UserStatus.ACTIVE))
                .thenReturn(List.of(activeAdmin));

        assertThat(service.notifyBackupForUnacknowledged()).isEqualTo(1);
        verify(staffPushService).pushSosEscalation(List.of(10), StaffPushService.Kind.SOS_BACKUP_ESCALATION, 5);

        when(supportRequestRepository.findIdsDueForOverdueEscalation(eq(RequestSource.STUDENT_SOS), eq(SosEscalationServiceImpl.UNCLAIMED_SOS_STATUSES), any()))
                .thenReturn(List.of(5));
        assertThat(service.escalateOverdueToSupervisor()).isEqualTo(1);
        verify(staffPushService).pushSosEscalation(List.of(1), StaffPushService.Kind.SOS_OVERDUE_ESCALATION, 5);
    }

    @Test
    void skipsBothEscalationScansWhenAnotherNodeHoldsAdvisoryLock() {
        SosEscalationServiceImpl lockedService = new SosEscalationServiceImpl(
                supportRequestRepository,
                dutyShiftRepository,
                userRepository,
                notificationRepository,
                mock(SystemConfigRepository.class),
                systemLogService,
                staffPushService,
                null,
                lockKey -> false
        );

        assertThat(lockedService.notifyBackupForUnacknowledged()).isZero();
        assertThat(lockedService.escalateOverdueToSupervisor()).isZero();
        verifyNoInteractions(supportRequestRepository, notificationRepository, staffPushService);
    }
}
