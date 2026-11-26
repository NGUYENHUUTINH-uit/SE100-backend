package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.appointment.AppointmentResponse;
import com.se100.se100backend.dto.appointment.BookAppointmentRequest;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.AppointmentRepository;
import com.se100.se100backend.repository.CounselorAvailabilityRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.service.StudentAppointmentService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class StudentAppointmentServiceImplTest {

    private CounselorAvailabilityRepository availabilityRepository;
    private AppointmentRepository appointmentRepository;
    private SystemLogService systemLogService;
    private StudentAppointmentServiceImpl service;
    private final User student = User.builder().userId(10).role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();
    private CounselorAvailability slot;

    @BeforeEach
    void setUp() {
        availabilityRepository = mock(CounselorAvailabilityRepository.class);
        appointmentRepository = mock(AppointmentRepository.class);
        StudentRepository studentRepository = mock(StudentRepository.class);
        systemLogService = mock(SystemLogService.class);
        service = new StudentAppointmentServiceImpl(availabilityRepository, appointmentRepository, studentRepository, systemLogService);

        User counselorUser = User.builder().userId(7).role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
        Counselor counselor = Counselor.builder().counselorId(7).user(counselorUser).fullName("ThS. Trần Minh Tâm").build();
        LocalDateTime start = LocalDateTime.now().plusDays(1).withHour(8).withMinute(0).withSecond(0).withNano(0);
        slot = CounselorAvailability.builder().availabilityId(5).counselor(counselor)
                .startTime(start).endTime(start.plusMinutes(50)).location("Phòng A1.204").build();
        when(availabilityRepository.findById(5)).thenReturn(Optional.of(slot));
        when(availabilityRepository.findBookedIds(List.of(5))).thenReturn(List.of());
        when(studentRepository.getReferenceById(10)).thenReturn(Student.builder().studentId(10).build());
        when(appointmentRepository.saveAndFlush(any())).thenAnswer(inv -> {
            Appointment ap = inv.getArgument(0);
            ap.setAppointmentId(42);
            return ap;
        });
    }

    private BookAppointmentRequest request() {
        return BookAppointmentRequest.builder().availabilityId(5).reason("  Áp lực thi cử  ").build();
    }

    private void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(expected);
    }

    @Test
    void book_createsPendingAppointmentCopyingSlotTimeAndLocation() {
        AppointmentResponse response = service.book(student, request());

        ArgumentCaptor<Appointment> saved = ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository).saveAndFlush(saved.capture());
        Appointment ap = saved.getValue();
        assertThat(ap.getStatus()).isEqualTo(AppointmentStatus.PENDING);
        assertThat(ap.getAvailability()).isSameAs(slot);
        assertThat(ap.getStartTime()).isEqualTo(slot.getStartTime());
        assertThat(ap.getLocation()).isEqualTo("Phòng A1.204");
        assertThat(ap.getReason()).isEqualTo("Áp lực thi cử");
        assertThat(response.getAppointmentId()).isEqualTo(42);
        assertThat(response.getCounselorName()).isEqualTo("ThS. Trần Minh Tâm");
        verify(systemLogService).log(student, StudentAppointmentServiceImpl.ACTION_BOOK, "Appointments", 42, LogResult.SUCCESS, null);
    }

    @Test
    void book_rejectsMissingDeletedOrInactiveCounselorSlot() {
        when(availabilityRepository.findById(99)).thenReturn(Optional.empty());
        assertError(() -> service.book(student, BookAppointmentRequest.builder().availabilityId(99).build()), ErrorCode.AVAILABILITY_NOT_FOUND);

        slot.getCounselor().getUser().setStatus(UserStatus.LOCKED);
        assertError(() -> service.book(student, request()), ErrorCode.AVAILABILITY_NOT_FOUND);

        slot.getCounselor().getUser().setStatus(UserStatus.ACTIVE);
        slot.setDeletedAt(LocalDateTime.now());
        assertError(() -> service.book(student, request()), ErrorCode.AVAILABILITY_NOT_FOUND);
    }

    @Test
    void book_rejectsPastSlot() {
        slot.setStartTime(LocalDateTime.now().minusMinutes(5));
        assertError(() -> service.book(student, request()), ErrorCode.APPOINTMENT_TIME_INVALID);
    }

    @Test
    void book_rejectsAlreadyBookedSlotAndStudentOverlap() {
        when(availabilityRepository.findBookedIds(List.of(5))).thenReturn(List.of(5));
        assertError(() -> service.book(student, request()), ErrorCode.SLOT_ALREADY_BOOKED);

        when(availabilityRepository.findBookedIds(List.of(5))).thenReturn(List.of());
        when(appointmentRepository.existsStudentOverlap(eq(10), any(), any(), any())).thenReturn(true);
        assertError(() -> service.book(student, request()), ErrorCode.STUDENT_APPOINTMENT_OVERLAP);
        verify(appointmentRepository, never()).saveAndFlush(any());
    }

    private static DataIntegrityViolationException dbError(String message) {
        return new DataIntegrityViolationException("could not execute statement", new SQLException(message));
    }

    @Test
    void book_translatesConcurrentDbConstraintViolations() {
        doThrow(dbError("duplicate key value violates unique constraint \"uq_appt_active_slot\"")).when(appointmentRepository).saveAndFlush(any());
        assertError(() -> service.book(student, request()), ErrorCode.SLOT_ALREADY_BOOKED);

        // Thông báo thật Neon trả về khi hai sinh viên đặt cùng một suất (đã kiểm tra trên DB)
        reset(appointmentRepository);
        doThrow(dbError("ERROR: conflicting key value violates exclusion constraint \"ex_appt_counselor_overlap\""))
                .when(appointmentRepository).saveAndFlush(any());
        assertError(() -> service.book(student, request()), ErrorCode.SLOT_ALREADY_BOOKED);

        reset(appointmentRepository);
        doThrow(dbError("conflicting key value violates exclusion constraint \"ex_appt_student_overlap\"")).when(appointmentRepository).saveAndFlush(any());
        assertError(() -> service.book(student, request()), ErrorCode.STUDENT_APPOINTMENT_OVERLAP);

        reset(appointmentRepository);
        doThrow(dbError("ERROR: Không đặt được suất đã qua giờ")).when(appointmentRepository).saveAndFlush(any());
        assertError(() -> service.book(student, request()), ErrorCode.APPOINTMENT_TIME_INVALID);
    }

    @Test
    void book_unknownDbErrorIsNotHidden() {
        doThrow(dbError("violates foreign key constraint \"fk_appt_profile\"")).when(appointmentRepository).saveAndFlush(any());
        assertThatThrownBy(() -> service.book(student, request())).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void list_usesUpcomingOrPastQuery() {
        service.listMyAppointments(student, StudentAppointmentService.Scope.UPCOMING);
        verify(appointmentRepository).findUpcoming(eq(10), any(), eq(AppointmentRepository.ACTIVE_STATUSES_WITH_RESCHEDULE));

        service.listMyAppointments(student, StudentAppointmentService.Scope.PAST);
        verify(appointmentRepository).findPast(eq(10), any(), eq(AppointmentRepository.ACTIVE_STATUSES_WITH_RESCHEDULE));
    }

    @Test
    void availableSlots_defaultsToTwoWeeksAndRejectsLongRange() {
        service.findAvailableSlots(null, null, null);
        verify(availabilityRepository).findOpenForStudents(isNull(), any(), any(), any(), eq(UserStatus.ACTIVE), eq(AppointmentRepository.ACTIVE_STATUSES));

        LocalDateTime from = LocalDateTime.now();
        assertError(() -> service.findAvailableSlots(null, from, from.plusDays(40)), ErrorCode.INVALID_REQUEST);
    }
}
