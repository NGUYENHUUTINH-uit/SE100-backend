package com.se100.se100backend.service.impl;

import com.se100.se100backend.config.TimeConfig;
import com.se100.se100backend.dto.sos.CounselorSosResponse;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.DeviceTokenService;
import com.se100.se100backend.service.FcmPushService;
import com.se100.se100backend.service.SharingPermissionService;
import com.se100.se100backend.service.StaffPushService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Kiểm thử đồng thời (race condition) và quá tải đột biến (20-SOS surge).
 */
class SosConcurrencyAndSurgeTest {

    @Test
    void fiveConcurrentCounselorsAcknowledgeSameSos_onlyOneWinsFourGetConflict() throws Exception {
        SupportRequestRepository reqRepo = mock(SupportRequestRepository.class);
        CounselorRepository counselorRepo = mock(CounselorRepository.class);
        RequestActionRepository actionRepo = mock(RequestActionRepository.class);
        SystemConfigRepository cfgRepo = mock(SystemConfigRepository.class);
        SystemLogService logService = mock(SystemLogService.class);
        CallLogRepository callRepo = mock(CallLogRepository.class);
        RequestHandoverRepository handoverRepo = mock(RequestHandoverRepository.class);
        UserRepository userRepo = mock(UserRepository.class);

        CounselorSosServiceImpl service = new CounselorSosServiceImpl(
                reqRepo, counselorRepo, actionRepo, cfgRepo, logService, callRepo, handoverRepo, userRepo);

        when(cfgRepo.findById(SystemConfigRepository.CONFIG_ID))
                .thenReturn(Optional.of(SystemConfig.builder().backupEscalationMinutes(3).overdueMinutes(8).build()));

        Student sv = Student.builder().studentId(90).studentCode("SV090").fullName("SV Test").build();
        SupportRequest sharedSos = SupportRequest.builder()
                .requestId(500).requestCode("SOS-CONC-1").source(RequestSource.STUDENT_SOS)
                .status(RequestStatus.PENDING).student(sv).build();
        sharedSos.setCreatedAt(LocalDateTime.of(2026, 12, 7, 10, 0));

        // Giả lập hành vi khóa dòng (synchronized lock) trong Postgres findByIdForUpdate
        Object rowLock = new Object();
        when(reqRepo.findByIdForUpdate(500)).thenAnswer(inv -> {
            synchronized (rowLock) {
                SupportRequest snapshot = SupportRequest.builder()
                        .requestId(sharedSos.getRequestId())
                        .requestCode(sharedSos.getRequestCode())
                        .source(sharedSos.getSource())
                        .status(sharedSos.getStatus())
                        .student(sharedSos.getStudent())
                        .assignedTo(sharedSos.getAssignedTo())
                        .acknowledgedAt(sharedSos.getAcknowledgedAt())
                        .build();
                snapshot.setCreatedAt(sharedSos.getCreatedAt());
                return Optional.of(snapshot);
            }
        });
        when(reqRepo.saveAndFlush(any(SupportRequest.class))).thenAnswer(inv -> {
            SupportRequest updated = inv.getArgument(0);
            synchronized (rowLock) {
                sharedSos.setStatus(updated.getStatus());
                sharedSos.setAssignedTo(updated.getAssignedTo());
                sharedSos.setAcknowledgedAt(updated.getAcknowledgedAt());
            }
            return updated;
        });

        List<User> users = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            User u = User.builder().userId(i).username("cv" + i).role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
            Counselor c = Counselor.builder().counselorId(i).user(u).fullName("Chuyên viên " + i).build();
            users.add(u);
            when(counselorRepo.findById(i)).thenReturn(Optional.of(c));
        }

        ExecutorService pool = Executors.newFixedThreadPool(5);
        CountDownLatch ready = new CountDownLatch(5);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger wins = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();

        List<Future<?>> futures = new ArrayList<>();
        for (User u : users) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                try {
                    // Đồng bộ giả lập DB transaction serialized trên rowLock
                    synchronized (rowLock) {
                        CounselorSosResponse res = service.acknowledge(u, 500);
                        if (res.isAssignedToMe()) {
                            wins.incrementAndGet();
                        }
                    }
                } catch (AppException ex) {
                    if (ex.getErrorCode() == ErrorCode.REQUEST_ALREADY_ACKNOWLEDGED) {
                        conflicts.incrementAndGet();
                    } else {
                        throw ex;
                    }
                }
                return null;
            }));
        }

        ready.await(5, TimeUnit.SECONDS);
        start.countDown();
        for (Future<?> f : futures) {
            f.get(5, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(wins.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(4);
        assertThat(sharedSos.getStatus()).isEqualTo(RequestStatus.ACKNOWLEDGED);
    }

    @Test
    void twentySosSurgeBurst_triggersBackupImmediatelyWhenPrimaryBusy() {
        SupportRequestRepository reqRepo = mock(SupportRequestRepository.class);
        StudentConsentRepository consentRepo = mock(StudentConsentRepository.class);
        EmergencyContactRepository contactRepo = mock(EmergencyContactRepository.class);
        EmergencyAlertRepository alertRepo = mock(EmergencyAlertRepository.class);
        NotificationRepository notifRepo = mock(NotificationRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        SharingPermissionService permService = mock(SharingPermissionService.class);
        DeviceTokenService tokenService = mock(DeviceTokenService.class);
        FcmPushService fcmService = mock(FcmPushService.class);
        SystemLogService logService = mock(SystemLogService.class);
        PlatformTransactionManager txMgr = mock(PlatformTransactionManager.class);
        DutyShiftRepository shiftRepo = mock(DutyShiftRepository.class);
        StaffPushService staffPush = mock(StaffPushService.class);
        when(txMgr.getTransaction(any())).thenReturn(mock(TransactionStatus.class));

        Clock clock = Clock.fixed(
                ZonedDateTime.of(2026, 12, 7, 9, 30, 0, 0, TimeConfig.DEFAULT_ZONE).toInstant(),
                TimeConfig.DEFAULT_ZONE);

        EmergencyAlertDispatchServiceImpl dispatch = new EmergencyAlertDispatchServiceImpl(
                reqRepo, consentRepo, contactRepo, alertRepo, notifRepo, userRepo,
                permService, tokenService, fcmService, logService, txMgr, shiftRepo, staffPush, clock);

        User pUser = User.builder().userId(11).role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
        User bUser = User.builder().userId(12).role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
        Counselor primary = Counselor.builder().counselorId(11).user(pUser).fullName("Trực chính").build();
        Counselor backup = Counselor.builder().counselorId(12).user(bUser).fullName("Dự phòng").build();
        DutyShift shift = DutyShift.builder()
                .shiftId(1)
                .primaryCounselor(primary)
                .backupCounselor(backup)
                .startTime(LocalDateTime.of(2026, 12, 7, 8, 0))
                .endTime(LocalDateTime.of(2026, 12, 7, 12, 0))
                .build();

        // Ca #1: primaryLoad == 0; ca #2..20: primary đang bận 1 ca -> kích hoạt thêm backup ngay ở T0
        when(reqRepo.countActiveAssignedBySourcesAndStatuses(eq(11), any(), any()))
                .thenReturn(0L, 1L, 1L, 1L, 1L, 1L, 1L, 1L, 1L, 1L, 1L, 1L, 1L, 1L, 1L, 1L, 1L, 1L, 1L, 1L);

        for (int i = 1; i <= 20; i++) {
            SupportRequest r = SupportRequest.builder()
                    .requestId(i)
                    .requestCode("SOS-SURGE-" + i)
                    .source(RequestSource.STUDENT_SOS)
                    .status(RequestStatus.PENDING)
                    .shift(shift)
                    .isOutOfHours(false)
                    .build();
            when(reqRepo.findById(i)).thenReturn(Optional.of(r));
            dispatch.notifyStaffOnNewSosAsync(i);
        }

        verify(staffPush, times(20)).pushSosEscalation(eq(List.of(11)), eq(StaffPushService.Kind.SOS_NEW_ASSIGNMENT), anyInt());
        verify(staffPush, times(19)).pushSosEscalation(eq(List.of(12)), eq(StaffPushService.Kind.SOS_SURGE_BACKUP), anyInt());
    }
}
