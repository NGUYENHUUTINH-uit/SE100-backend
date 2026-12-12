package com.se100.se100backend.service.impl;

import com.se100.se100backend.config.TimeConfig;
import com.se100.se100backend.dto.shift.CurrentShiftResponse;
import com.se100.se100backend.dto.shift.DutyShiftViewResponse;
import com.se100.se100backend.dto.shift.MyDutyShiftResponse;
import com.se100.se100backend.dto.shift.UpsertDutyShiftRequest;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.DutyShift;
import com.se100.se100backend.entity.ServiceHour;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.DutyShiftRepository;
import com.se100.se100backend.repository.ServiceHourRepository;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DutyShiftServiceImplTest {

    private DutyShiftRepository dutyShiftRepository;
    private CounselorRepository counselorRepository;
    private UserRepository userRepository;
    private ServiceHourRepository serviceHourRepository;
    private SystemLogService systemLogService;
    private DutyShiftServiceImpl service;

    private final Clock fixedClock = Clock.fixed(
            ZonedDateTime.of(2026, 12, 7, 10, 0, 0, 0, TimeConfig.DEFAULT_ZONE).toInstant(),
            TimeConfig.DEFAULT_ZONE
    );

    private User admin;
    private Counselor primary;
    private Counselor backup;

    @BeforeEach
    void setUp() {
        dutyShiftRepository = mock(DutyShiftRepository.class);
        counselorRepository = mock(CounselorRepository.class);
        userRepository = mock(UserRepository.class);
        serviceHourRepository = mock(ServiceHourRepository.class);
        systemLogService = mock(SystemLogService.class);
        service = new DutyShiftServiceImpl(dutyShiftRepository, counselorRepository, userRepository,
                serviceHourRepository, systemLogService, fixedClock);

        admin = User.builder().userId(1).username("admin").role(UserRole.ADMIN).status(UserStatus.ACTIVE).build();
        User u1 = User.builder().userId(11).username("cv1").role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
        User u2 = User.builder().userId(12).username("cv2").role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
        primary = Counselor.builder().counselorId(11).user(u1).fullName("ThS. Trực Chính").internalPhone("0281111111").build();
        backup = Counselor.builder().counselorId(12).user(u2).fullName("ThS. Dự Phòng").internalPhone("0282222222").build();

        when(userRepository.findById(1)).thenReturn(Optional.of(admin));
        when(counselorRepository.findById(11)).thenReturn(Optional.of(primary));
        when(counselorRepository.findById(12)).thenReturn(Optional.of(backup));
    }

    @Test
    void upsertShift_createsValidShiftAndWritesAuditLog() {
        UpsertDutyShiftRequest req = UpsertDutyShiftRequest.builder()
                .shiftDate(LocalDate.of(2026, 12, 7))
                .startTime(LocalTime.of(13, 0))
                .endTime(LocalTime.of(17, 0))
                .primaryCounselorId(11)
                .backupCounselorId(12)
                .build();
        when(dutyShiftRepository.existsOverlap(any(), any(), isNull())).thenReturn(false);
        when(dutyShiftRepository.saveAndFlush(any(DutyShift.class))).thenAnswer(inv -> {
            DutyShift s = inv.getArgument(0);
            s.setShiftId(99);
            return s;
        });

        DutyShiftViewResponse res = service.upsertShift(admin, req);

        assertThat(res.getShiftId()).isEqualTo(99);
        assertThat(res.getPrimary().getFullName()).isEqualTo("ThS. Trực Chính");
        assertThat(res.getBackup().getFullName()).isEqualTo("ThS. Dự Phòng");
        assertThat(res.getEscalationContactId()).isEqualTo(1);
        verify(systemLogService).log(eq(admin), eq(DutyShiftServiceImpl.ACTION_UPSERT_SHIFT),
                eq("DutyShift"), eq(99), eq(LogResult.SUCCESS), anyString());
    }

    @Test
    void upsertShift_rejectsSamePrimaryAndBackup() {
        UpsertDutyShiftRequest req = UpsertDutyShiftRequest.builder()
                .shiftDate(LocalDate.of(2026, 12, 7))
                .startTime(LocalTime.of(13, 0))
                .endTime(LocalTime.of(17, 0))
                .primaryCounselorId(11)
                .backupCounselorId(11)
                .build();

        assertThatThrownBy(() -> service.upsertShift(admin, req))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SHIFT_INVALID);
    }

    @Test
    void upsertShift_rejectsDayWithoutServiceHours() {
        // 13/12/2026 là Chủ nhật; cấu hình chỉ phục vụ Thứ 2
        when(serviceHourRepository.findAllByOrderByDayOfWeekAsc()).thenReturn(List.of(
                ServiceHour.builder().dayOfWeek(1).openTime(LocalTime.of(8, 0)).closeTime(LocalTime.of(17, 0)).build()
        ));
        UpsertDutyShiftRequest req = UpsertDutyShiftRequest.builder()
                .shiftDate(LocalDate.of(2026, 12, 13))
                .startTime(LocalTime.of(8, 0))
                .endTime(LocalTime.of(12, 0))
                .primaryCounselorId(11)
                .backupCounselorId(12)
                .build();

        assertThatThrownBy(() -> service.upsertShift(admin, req))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("ngày phục vụ")
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SHIFT_INVALID);
        verify(dutyShiftRepository, org.mockito.Mockito.never()).saveAndFlush(any());
    }

    @Test
    void upsertShift_rejectsLockedCounselor() {
        backup.getUser().setStatus(UserStatus.LOCKED);
        UpsertDutyShiftRequest req = UpsertDutyShiftRequest.builder()
                .shiftDate(LocalDate.of(2026, 12, 7))
                .startTime(LocalTime.of(13, 0))
                .endTime(LocalTime.of(17, 0))
                .primaryCounselorId(11)
                .backupCounselorId(12)
                .build();

        assertThatThrownBy(() -> service.upsertShift(admin, req))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SHIFT_INVALID);
    }

    @Test
    void upsertShift_rejectsOverlapAndHandlesConcurrentExclusionConstraint() {
        UpsertDutyShiftRequest req = UpsertDutyShiftRequest.builder()
                .shiftDate(LocalDate.of(2026, 12, 7))
                .startTime(LocalTime.of(13, 0))
                .endTime(LocalTime.of(17, 0))
                .primaryCounselorId(11)
                .backupCounselorId(12)
                .build();
        when(dutyShiftRepository.existsOverlap(any(), any(), isNull())).thenReturn(true);

        assertThatThrownBy(() -> service.upsertShift(admin, req))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SHIFT_OVERLAP);

        when(dutyShiftRepository.existsOverlap(any(), any(), isNull())).thenReturn(false);
        when(dutyShiftRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("ex_shift_no_overlap"));

        assertThatThrownBy(() -> service.upsertShift(admin, req))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SHIFT_OVERLAP);
    }

    @Test
    void deleteShift_rejectsLinkedSosConflict() {
        DutyShift future = DutyShift.builder()
                .shiftId(50)
                .shiftDate(LocalDate.of(2026, 12, 8))
                .startTime(LocalDateTime.of(2026, 12, 8, 8, 0))
                .endTime(LocalDateTime.of(2026, 12, 8, 12, 0))
                .primaryCounselor(primary)
                .backupCounselor(backup)
                .build();
        when(dutyShiftRepository.findByIdWithDetails(50)).thenReturn(Optional.of(future));
        doThrow(new DataIntegrityViolationException("fk_req_shift")).when(dutyShiftRepository).flush();

        assertThatThrownBy(() -> service.deleteShift(admin, 50))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.DATA_CONFLICT);
    }

    @Test
    void getCurrentShiftAndMyShifts_detectRolesAndServiceHours() {
        DutyShift covering = DutyShift.builder()
                .shiftId(10)
                .shiftDate(LocalDate.of(2026, 12, 7))
                .startTime(LocalDateTime.of(2026, 12, 7, 8, 0))
                .endTime(LocalDateTime.of(2026, 12, 7, 12, 0))
                .primaryCounselor(primary)
                .backupCounselor(backup)
                .escalationContact(admin)
                .build();
        when(dutyShiftRepository.findCovering(any())).thenReturn(List.of(covering));
        when(serviceHourRepository.findAllByOrderByDayOfWeekAsc()).thenReturn(List.of(
                ServiceHour.builder().dayOfWeek(1).openTime(LocalTime.of(8, 0)).closeTime(LocalTime.of(17, 0)).build()
        ));
        when(dutyShiftRepository.findForCounselorInDateRange(eq(12), any(), any())).thenReturn(List.of(covering));

        CurrentShiftResponse currentForBackup = service.getCurrentShift(backup.getUser());
        assertThat(currentForBackup.getMyRole()).isEqualTo("BACKUP");
        assertThat(currentForBackup.isWithinServiceHours()).isTrue();
        assertThat(currentForBackup.getPrimary().getInternalPhone()).isEqualTo("0281111111");

        List<MyDutyShiftResponse> myShifts = service.listMyShifts(backup.getUser(), LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 13));
        assertThat(myShifts).singleElement().satisfies(s -> assertThat(s.getRole()).isEqualTo("BACKUP"));
    }

    @Test
    void listShifts_marksPrimaryOrBackupInactiveWhenLocked() {
        primary.getUser().setStatus(UserStatus.LOCKED);
        DutyShift shift = DutyShift.builder()
                .shiftId(20)
                .shiftDate(LocalDate.of(2026, 12, 8))
                .startTime(LocalDateTime.of(2026, 12, 8, 8, 0))
                .endTime(LocalDateTime.of(2026, 12, 8, 12, 0))
                .primaryCounselor(primary)
                .backupCounselor(backup)
                .escalationContact(admin)
                .build();
        when(dutyShiftRepository.findInDateRange(any(), any())).thenReturn(List.of(shift));

        List<DutyShiftViewResponse> views = service.listShifts(LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 8));

        assertThat(views).singleElement().satisfies(v -> {
            assertThat(v.isPrimaryInactive()).isTrue();
            assertThat(v.isBackupInactive()).isFalse();
        });
    }
}
