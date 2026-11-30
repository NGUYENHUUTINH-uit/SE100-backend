package com.se100.se100backend.service.impl;

import com.se100.se100backend.entity.Appointment;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.repository.AppointmentRepository;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AppointmentExpirationServiceImplTest {

    private AppointmentRepository appointmentRepository;
    private SystemLogService systemLogService;
    private AppointmentExpirationServiceImpl service;

    @BeforeEach
    void setUp() {
        appointmentRepository = mock(AppointmentRepository.class);
        systemLogService = mock(SystemLogService.class);
        service = new AppointmentExpirationServiceImpl(appointmentRepository, systemLogService);
        when(appointmentRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void expireOverdueAppointments_marksOverduePendingAndRescheduleRequestedAsExpiredAndLogs() {
        Appointment overduePending = Appointment.builder()
                .appointmentId(11)
                .status(AppointmentStatus.PENDING)
                .startTime(LocalDateTime.now().minusMinutes(30))
                .build();
        Appointment overdueReschedule = Appointment.builder()
                .appointmentId(12)
                .status(AppointmentStatus.RESCHEDULE_REQUESTED)
                .startTime(LocalDateTime.now().minusHours(2))
                .build();

        when(appointmentRepository.findOverdueByStatuses(any(), eq(AppointmentRepository.EXPIRABLE_STATUSES)))
                .thenReturn(List.of(overduePending, overdueReschedule));

        int expiredCount = service.expireOverdueAppointments();

        assertThat(expiredCount).isEqualTo(2);
        assertThat(overduePending.getStatus()).isEqualTo(AppointmentStatus.EXPIRED);
        assertThat(overdueReschedule.getStatus()).isEqualTo(AppointmentStatus.EXPIRED);
        verify(appointmentRepository).saveAndFlush(overduePending);
        verify(appointmentRepository).saveAndFlush(overdueReschedule);
        verify(systemLogService).log(
                isNull(),
                eq(AppointmentExpirationServiceImpl.ACTION_AUTO_EXPIRE),
                eq("Appointments"),
                eq(11),
                eq(LogResult.SUCCESS),
                contains("PENDING")
        );
        verify(systemLogService).log(
                isNull(),
                eq(AppointmentExpirationServiceImpl.ACTION_AUTO_EXPIRE),
                eq("Appointments"),
                eq(12),
                eq(LogResult.SUCCESS),
                contains("RESCHEDULE_REQUESTED")
        );
    }

    @Test
    void expireOverdueAppointments_returnsZeroWithoutWritesWhenEmpty() {
        when(appointmentRepository.findOverdueByStatuses(any(), eq(AppointmentRepository.EXPIRABLE_STATUSES)))
                .thenReturn(List.of());

        assertThat(service.expireOverdueAppointments()).isZero();
        verify(appointmentRepository, never()).saveAndFlush(any());
        verifyNoInteractions(systemLogService);
    }

    @Test
    void expireOverdueForCounselorAndStudent_useScopedQueries() {
        Appointment counselorOverdue = Appointment.builder()
                .appointmentId(21)
                .status(AppointmentStatus.PENDING)
                .startTime(LocalDateTime.now().minusMinutes(5))
                .build();
        Appointment studentOverdue = Appointment.builder()
                .appointmentId(22)
                .status(AppointmentStatus.RESCHEDULE_REQUESTED)
                .startTime(LocalDateTime.now().minusMinutes(10))
                .build();

        when(appointmentRepository.findOverdueForCounselorByStatuses(eq(7), any(), eq(AppointmentRepository.EXPIRABLE_STATUSES)))
                .thenReturn(List.of(counselorOverdue));
        when(appointmentRepository.findOverdueForStudentByStatuses(eq(10), any(), eq(AppointmentRepository.EXPIRABLE_STATUSES)))
                .thenReturn(List.of(studentOverdue));

        assertThat(service.expireOverdueForCounselor(7)).isEqualTo(1);
        assertThat(counselorOverdue.getStatus()).isEqualTo(AppointmentStatus.EXPIRED);

        assertThat(service.expireOverdueForStudent(10)).isEqualTo(1);
        assertThat(studentOverdue.getStatus()).isEqualTo(AppointmentStatus.EXPIRED);

        verify(systemLogService).log(isNull(), eq(AppointmentExpirationServiceImpl.ACTION_AUTO_EXPIRE),
                eq("Appointments"), eq(21), eq(LogResult.SUCCESS), anyString());
        verify(systemLogService).log(isNull(), eq(AppointmentExpirationServiceImpl.ACTION_AUTO_EXPIRE),
                eq("Appointments"), eq(22), eq(LogResult.SUCCESS), anyString());
    }
}
