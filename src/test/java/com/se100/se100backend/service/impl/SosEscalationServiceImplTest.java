package com.se100.se100backend.service.impl;

import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.repository.*;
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
        service = new SosEscalationServiceImpl(supportRequestRepository, dutyShiftRepository, userRepository,
                notificationRepository, systemConfigRepository, systemLogService);
        when(systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID))
                .thenReturn(Optional.of(SystemConfig.builder().backupEscalationMinutes(3).build()));

        sos = SupportRequest.builder().requestId(5).requestCode("SOS-1").source(RequestSource.STUDENT_SOS)
                .status(RequestStatus.PENDING).build();
        when(supportRequestRepository.findIdsDueForBackupEscalation(eq(RequestSource.STUDENT_SOS), eq(RequestStatus.PENDING), any()))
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
        User backupUser = User.builder().userId(9).build();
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
}
