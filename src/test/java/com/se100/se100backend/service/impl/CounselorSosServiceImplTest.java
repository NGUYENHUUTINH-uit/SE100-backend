package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.sos.CounselorSosResponse;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CounselorSosServiceImplTest {

    private SupportRequestRepository supportRequestRepository;
    private RequestActionRepository requestActionRepository;
    private SystemLogService systemLogService;
    private CounselorSosServiceImpl service;
    private final User me = User.builder().userId(7).role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
    private final Counselor meCounselor = Counselor.builder().counselorId(7).fullName("ThS. Tâm").build();
    private SupportRequest sos;

    @BeforeEach
    void setUp() {
        supportRequestRepository = mock(SupportRequestRepository.class);
        CounselorRepository counselorRepository = mock(CounselorRepository.class);
        requestActionRepository = mock(RequestActionRepository.class);
        SystemConfigRepository systemConfigRepository = mock(SystemConfigRepository.class);
        systemLogService = mock(SystemLogService.class);
        service = new CounselorSosServiceImpl(supportRequestRepository, counselorRepository, requestActionRepository,
                systemConfigRepository, systemLogService);
        when(counselorRepository.findById(7)).thenReturn(Optional.of(meCounselor));
        when(systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID))
                .thenReturn(Optional.of(SystemConfig.builder().backupEscalationMinutes(3).build()));

        sos = SupportRequest.builder().requestId(5).requestCode("SOS-1").source(RequestSource.STUDENT_SOS)
                .status(RequestStatus.PENDING)
                .student(Student.builder().studentId(10).studentCode("23520001").fullName("Lê Văn Học").build())
                .build();
        sos.setCreatedAt(LocalDateTime.of(2026, 12, 1, 10, 0));
        when(supportRequestRepository.findByIdForUpdate(5)).thenReturn(Optional.of(sos));
        when(supportRequestRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private void assertError(ErrorCode expected) {
        assertThatThrownBy(() -> service.acknowledge(me, 5)).isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(expected);
        verify(supportRequestRepository, never()).saveAndFlush(any());
        verify(systemLogService, atLeastOnce()).log(eq(me), eq(CounselorSosServiceImpl.LOG_ACTION_ACKNOWLEDGE), any(), eq(5),
                eq(LogResult.DENIED), any());
    }

    @Test
    void acknowledgeLocksEventToCounselor() {
        CounselorSosResponse res = service.acknowledge(me, 5);

        assertThat(sos.getStatus()).isEqualTo(RequestStatus.ACKNOWLEDGED);
        assertThat(sos.getAssignedTo()).isSameAs(meCounselor);
        assertThat(sos.getAcknowledgedAt()).isNotNull();
        assertThat(res.isAssignedToMe()).isTrue();
        assertThat(res.getBackupDueAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 10, 3));
        verify(requestActionRepository).save(any());
        verify(systemLogService).log(eq(me), eq(CounselorSosServiceImpl.LOG_ACTION_ACKNOWLEDGE), any(), eq(5),
                eq(LogResult.SUCCESS), any());
    }

    @Test
    void secondCounselorGetsConflictWithOwnerName() {
        sos.setAssignedTo(Counselor.builder().counselorId(8).fullName("ThS. Bình").build());
        sos.setAcknowledgedAt(LocalDateTime.now());
        sos.setStatus(RequestStatus.ACKNOWLEDGED);

        assertThatThrownBy(() -> service.acknowledge(me, 5)).hasMessageContaining("ThS. Bình");
        assertError(ErrorCode.REQUEST_ALREADY_ACKNOWLEDGED);
    }

    @Test
    void overdueStillAcknowledgeable() {
        sos.setStatus(RequestStatus.OVERDUE);
        service.acknowledge(me, 5);
        assertThat(sos.getStatus()).isEqualTo(RequestStatus.ACKNOWLEDGED);
    }

    @Test
    void closedRejected() {
        sos.setStatus(RequestStatus.CLOSED);
        assertError(ErrorCode.EVENT_ALREADY_CLOSED);
    }

    @Test
    void normalRequestIsNotSos() {
        sos.setSource(RequestSource.NORMAL);
        assertThatThrownBy(() -> service.acknowledge(me, 5)).isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.REQUEST_NOT_FOUND);
    }

    @Test
    void listHidesClosedAndFalseSos() {
        SupportRequest closed = SupportRequest.builder().requestId(6).status(RequestStatus.CLOSED).student(sos.getStudent()).build();
        SupportRequest falseSos = SupportRequest.builder().requestId(7).status(RequestStatus.PENDING).isFalseSos(true).student(sos.getStudent()).build();
        when(supportRequestRepository.findAllActiveBySourceWithDetails(RequestSource.STUDENT_SOS)).thenReturn(List.of(sos, closed, falseSos));

        assertThat(service.listActive(me)).extracting(CounselorSosResponse::getRequestId).containsExactly(5);
    }
}
