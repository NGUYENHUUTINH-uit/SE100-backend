package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.appointment.CounselorAppointmentResponse;
import com.se100.se100backend.dto.appointment.RejectAppointmentRequest;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.event.AppointmentStatusChangedEvent;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.AppointmentRepository;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.service.AppointmentExpirationService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CounselorAppointmentServiceImplTest {

    private AppointmentRepository appointmentRepository;
    private CounselorRepository counselorRepository;
    private AppointmentExpirationService appointmentExpirationService;
    private SystemLogService systemLogService;
    private ApplicationEventPublisher eventPublisher;
    private CounselorAppointmentServiceImpl service;

    private final User counselorUser = User.builder().userId(7).role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
    private final User substituteUser = User.builder().userId(8).role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
    private final User studentUser = User.builder().userId(10).role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();

    private Counselor primaryCounselor;
    private Counselor substituteCounselor;
    private Student student;
    private CounselorAvailability slot;

    @BeforeEach
    void setUp() {
        appointmentRepository = mock(AppointmentRepository.class);
        counselorRepository = mock(CounselorRepository.class);
        appointmentExpirationService = mock(AppointmentExpirationService.class);
        systemLogService = mock(SystemLogService.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        service = new CounselorAppointmentServiceImpl(
                appointmentRepository, counselorRepository, appointmentExpirationService, systemLogService, eventPublisher);

        primaryCounselor = Counselor.builder().counselorId(7).user(counselorUser).fullName("ThS. Trần Minh Tâm").build();
        substituteCounselor = Counselor.builder().counselorId(8).user(substituteUser).fullName("ThS. Lê Hoàng").build();
        student = Student.builder().studentId(10).user(studentUser).studentCode("21522648").fullName("Nguyễn Hữu Tính")
                .faculty("CNPM").phoneNumber("0901234567").isPhoneVerified(true).build();
        LocalDateTime start = LocalDateTime.now().plusDays(1).withHour(9).withMinute(0).withSecond(0).withNano(0);
        slot = CounselorAvailability.builder().availabilityId(55).counselor(primaryCounselor)
                .startTime(start).endTime(start.plusMinutes(50)).location("Phòng A1.204").build();

        when(counselorRepository.findById(7)).thenReturn(Optional.of(primaryCounselor));
        when(counselorRepository.findById(8)).thenReturn(Optional.of(substituteCounselor));
        when(appointmentRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private Appointment buildAppointment(AppointmentStatus status, LocalDateTime startTime) {
        return Appointment.builder()
                .appointmentId(100)
                .student(student)
                .counselor(primaryCounselor)
                .availability(slot)
                .status(status)
                .startTime(startTime)
                .endTime(startTime.plusMinutes(50))
                .location("Phòng A1.204")
                .reason("Áp lực học tập")
                .build();
    }

    private void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(expected);
    }

    @Test
    void listMyAppointments_returnsAllOrFilteredWithDerivedFlags() {
        Appointment subAppt = buildAppointment(AppointmentStatus.COMPLETED, LocalDateTime.now().minusDays(1));
        subAppt.setSubstituteCounselor(substituteCounselor);

        Appointment cancelledByStudent = buildAppointment(AppointmentStatus.CANCELLED, LocalDateTime.now().plusDays(2));
        cancelledByStudent.setAppointmentId(101);
        cancelledByStudent.setCancelledBy(studentUser);
        cancelledByStudent.setCancelledReason("Bận thi");

        when(appointmentRepository.findAllForCounselor(8)).thenReturn(List.of(subAppt, cancelledByStudent));
        List<CounselorAppointmentResponse> all = service.listMyAppointments(substituteUser, null);

        verify(appointmentExpirationService).expireOverdueForCounselor(8);
        assertThat(all).hasSize(2);
        assertThat(all.get(0).isSubstituteForMe()).isTrue();
        assertThat(all.get(0).isNeedsSessionNote()).isTrue();
        assertThat(all.get(0).getSessionId()).isNull();
        assertThat(all.get(1).getCancelledByRole()).isEqualTo(UserRole.STUDENT);

        when(appointmentRepository.findAllForCounselorByStatus(7, AppointmentStatus.PENDING)).thenReturn(List.of());
        assertThat(service.listMyAppointments(counselorUser, AppointmentStatus.PENDING)).isEmpty();
        verify(appointmentExpirationService).expireOverdueForCounselor(7);
        verify(appointmentRepository).findAllForCounselorByStatus(7, AppointmentStatus.PENDING);
    }

    @Test
    void listMyAppointments_computesNeedsSessionNoteForPastConfirmedOnly() {
        Appointment pastConfirmed = buildAppointment(AppointmentStatus.CONFIRMED, LocalDateTime.now().minusHours(2));
        Appointment futureConfirmed = buildAppointment(AppointmentStatus.CONFIRMED, LocalDateTime.now().plusDays(1));
        futureConfirmed.setAppointmentId(101);
        Appointment pastConfirmedWithSession = buildAppointment(AppointmentStatus.CONFIRMED, LocalDateTime.now().minusHours(3));
        pastConfirmedWithSession.setAppointmentId(102);
        pastConfirmedWithSession.setSession(CounselingSession.builder().sessionId(55).build());

        when(appointmentRepository.findAllForCounselor(7))
                .thenReturn(List.of(pastConfirmed, futureConfirmed, pastConfirmedWithSession));

        List<CounselorAppointmentResponse> list = service.listMyAppointments(counselorUser, null);

        assertThat(list).extracting(CounselorAppointmentResponse::isNeedsSessionNote)
                .containsExactly(true, false, false);
    }

    @Test
    void confirm_updatesPendingAppointmentAndLogs() {
        Appointment ap = buildAppointment(AppointmentStatus.PENDING, LocalDateTime.now().plusDays(1));
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(ap));

        CounselorAppointmentResponse resp = service.confirm(counselorUser, 100);

        assertThat(ap.getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        assertThat(ap.getConfirmedBy()).isSameAs(primaryCounselor);
        assertThat(ap.getConfirmedAt()).isNotNull();
        assertThat(resp.getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        verify(systemLogService).log(counselorUser, CounselorAppointmentServiceImpl.ACTION_CONFIRM,
                "Appointments", 100, LogResult.SUCCESS, null);
        ArgumentCaptor<AppointmentStatusChangedEvent> eventCaptor =
                ArgumentCaptor.forClass(AppointmentStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().getAppointmentId()).isEqualTo(100);
        assertThat(eventCaptor.getValue().getStudentUserId()).isEqualTo(10);
        assertThat(eventCaptor.getValue().getAction()).isEqualTo(AppointmentStatusChangedEvent.Action.CONFIRMED);
    }

    @Test
    void confirm_rejectsInvalidStatusPastTimeOrNonOwner() {
        Appointment apConfirmed = buildAppointment(AppointmentStatus.CONFIRMED, LocalDateTime.now().plusDays(1));
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(apConfirmed));
        assertError(() -> service.confirm(counselorUser, 100), ErrorCode.APPOINTMENT_STATUS_INVALID);

        Appointment apPendingPast = buildAppointment(AppointmentStatus.PENDING, LocalDateTime.now().minusMinutes(10));
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(apPendingPast));
        assertError(() -> service.confirm(counselorUser, 100), ErrorCode.APPOINTMENT_TIME_INVALID);

        Appointment apPending = buildAppointment(AppointmentStatus.PENDING, LocalDateTime.now().plusDays(1));
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(apPending));
        assertError(() -> service.confirm(substituteUser, 100), ErrorCode.APPOINTMENT_ACCESS_DENIED);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void keep_restoresConfirmedClearsRescheduleNoteAndTranslatesConflict() {
        Appointment ap = buildAppointment(AppointmentStatus.RESCHEDULE_REQUESTED, LocalDateTime.now().plusDays(1));
        ap.setRescheduleNote("Xin đổi sang thứ 5");
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(ap));

        CounselorAppointmentResponse resp = service.keep(counselorUser, 100);

        assertThat(ap.getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        assertThat(ap.getRescheduleNote()).isNull();
        assertThat(resp.getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        verify(systemLogService).log(counselorUser, CounselorAppointmentServiceImpl.ACTION_KEEP,
                "Appointments", 100, LogResult.SUCCESS, null);
        ArgumentCaptor<AppointmentStatusChangedEvent> eventCaptor =
                ArgumentCaptor.forClass(AppointmentStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().getAction()).isEqualTo(AppointmentStatusChangedEvent.Action.KEPT);

        ap.setStatus(AppointmentStatus.RESCHEDULE_REQUESTED);
        when(appointmentRepository.saveAndFlush(any())).thenThrow(
                new DataIntegrityViolationException("duplicate", new SQLException("uq_appt_active_slot")));
        assertError(() -> service.keep(counselorUser, 100), ErrorCode.SLOT_ALREADY_BOOKED);
    }

    @Test
    void keep_rejectsWrongStatusOrPastTime() {
        Appointment pending = buildAppointment(AppointmentStatus.PENDING, LocalDateTime.now().plusDays(1));
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(pending));
        assertError(() -> service.keep(counselorUser, 100), ErrorCode.APPOINTMENT_STATUS_INVALID);

        Appointment pastReschedule = buildAppointment(AppointmentStatus.RESCHEDULE_REQUESTED, LocalDateTime.now().minusHours(2));
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(pastReschedule));
        assertError(() -> service.keep(counselorUser, 100), ErrorCode.APPOINTMENT_TIME_INVALID);
    }

    @Test
    void reject_cancelsActiveFutureAppointmentAndRejectsPastOrTerminal() {
        Appointment ap = buildAppointment(AppointmentStatus.PENDING, LocalDateTime.now().plusDays(1));
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(ap));

        CounselorAppointmentResponse resp = service.reject(counselorUser, 100,
                RejectAppointmentRequest.builder().reason("  Trùng lịch công tác  ").build());

        assertThat(ap.getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
        assertThat(ap.getCancelledReason()).isEqualTo("Trùng lịch công tác");
        assertThat(ap.getCancelledBy()).isSameAs(counselorUser);
        assertThat(resp.getCancelledByRole()).isEqualTo(UserRole.COUNSELOR);
        verify(systemLogService).log(counselorUser, CounselorAppointmentServiceImpl.ACTION_REJECT,
                "Appointments", 100, LogResult.SUCCESS, "Trùng lịch công tác");
        ArgumentCaptor<AppointmentStatusChangedEvent> rejectCaptor =
                ArgumentCaptor.forClass(AppointmentStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(rejectCaptor.capture());
        assertThat(rejectCaptor.getValue().getAction()).isEqualTo(AppointmentStatusChangedEvent.Action.REJECTED);

        assertError(() -> service.reject(counselorUser, 100, RejectAppointmentRequest.builder().reason("x").build()),
                ErrorCode.APPOINTMENT_STATUS_INVALID);

        Appointment pastConfirmed = buildAppointment(AppointmentStatus.CONFIRMED, LocalDateTime.now().minusHours(1));
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(pastConfirmed));
        assertError(() -> service.reject(counselorUser, 100, RejectAppointmentRequest.builder().reason("x").build()),
                ErrorCode.CANNOT_CANCEL_PAST_APPOINTMENT);

        Appointment expiredAp = buildAppointment(AppointmentStatus.EXPIRED, LocalDateTime.now().minusHours(1));
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(expiredAp));
        assertError(() -> service.reject(counselorUser, 100, RejectAppointmentRequest.builder().reason("x").build()),
                ErrorCode.APPOINTMENT_STATUS_INVALID);
    }

    @Test
    void markNoShow_succeedsAfterStartTimeAndRejectsBeforeStartTimeOrNonConfirmed() {
        Appointment started = buildAppointment(AppointmentStatus.CONFIRMED, LocalDateTime.now().minusMinutes(15));
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(started));

        CounselorAppointmentResponse resp = service.markNoShow(counselorUser, 100);
        assertThat(resp.getStatus()).isEqualTo(AppointmentStatus.NO_SHOW);
        verify(systemLogService).log(counselorUser, CounselorAppointmentServiceImpl.ACTION_NO_SHOW,
                "Appointments", 100, LogResult.SUCCESS, null);
        verifyNoInteractions(eventPublisher);

        Appointment future = buildAppointment(AppointmentStatus.CONFIRMED, LocalDateTime.now().plusHours(2));
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(future));
        assertError(() -> service.markNoShow(counselorUser, 100), ErrorCode.APPOINTMENT_NOT_STARTED_YET);

        Appointment pending = buildAppointment(AppointmentStatus.PENDING, LocalDateTime.now().minusMinutes(15));
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(pending));
        assertError(() -> service.markNoShow(counselorUser, 100), ErrorCode.APPOINTMENT_STATUS_INVALID);
    }
}
