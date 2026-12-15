package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.sos.SosResponse;
import com.se100.se100backend.dto.sos.TriggerSosRequest;
import com.se100.se100backend.entity.EmergencyContact;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.event.SosAlertTriggeredEvent;
import com.se100.se100backend.repository.EmergencyContactRepository;
import com.se100.se100backend.repository.RequestUpdateRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.SupportRequestRepository;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SosServiceImplTest {

        @Mock
        private SupportRequestRepository supportRequestRepository;

        @Mock
        private StudentRepository studentRepository;

        @Mock
        private EmergencyContactRepository emergencyContactRepository;

        @Mock
        private RequestUpdateRepository requestUpdateRepository;

        @Mock
        private SystemLogService systemLogService;

        @Mock
        private ApplicationEventPublisher eventPublisher;

        @Mock
        private com.se100.se100backend.repository.DutyShiftRepository dutyShiftRepository;

        @Mock
        private com.se100.se100backend.repository.ServiceHourRepository serviceHourRepository;

        @Mock
        private com.se100.se100backend.repository.EmergencyAlertRepository emergencyAlertRepository;

        @InjectMocks
        private SosServiceImpl sosService;

        private User studentUser;
        private Student student;
        private EmergencyContact primaryContact;

        @BeforeEach
        void setUp() {
                studentUser = User.builder()
                                .userId(101)
                                .username("21520001")
                                .role(UserRole.STUDENT)
                                .status(UserStatus.ACTIVE)
                                .build();

                student = Student.builder()
                                .studentId(101)
                                .studentCode("21520001")
                                .fullName("Trương Tiến")
                                .phoneNumber("0912345678")
                                .build();

                primaryContact = EmergencyContact.builder()
                                .contactId(1)
                                .student(student)
                                .priority(1)
                                .fullName("Nguyễn Thị Mẹ")
                                .phoneNumber("0987654321")
                                .isVerified(true)
                                .build();
        }

        @Test
        void triggerSosSuccessWithCoordinatesAndContacts() {
                when(studentRepository.findById(101)).thenReturn(Optional.of(student));
                when(supportRequestRepository.findByStudentAndIdempotencyKey(eq(student), anyString()))
                                .thenReturn(Optional.empty());
                when(supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                                eq(student), eq(RequestSource.STUDENT_SOS), any()))
                                .thenReturn(Optional.empty());
                when(emergencyContactRepository.findActiveByStudentId(101)).thenReturn(List.of(primaryContact));

                when(supportRequestRepository.saveAndFlush(any(SupportRequest.class))).thenAnswer(invocation -> {
                        SupportRequest r = invocation.getArgument(0);
                        r.setRequestId(999);
                        return r;
                });

                TriggerSosRequest request = TriggerSosRequest.builder()
                                .idempotencyKey("uuid-12345")
                                .latitude(10.8700)
                                .longitude(106.8030)
                                .triggeredAt(LocalDateTime.now())
                                .build();

                SosResponse response = sosService.triggerSos(studentUser, request);

                assertNotNull(response);
                assertEquals(999, response.getRequestId());
                assertTrue(response.getRequestCode().startsWith("SOS-"));
                assertEquals(RequestStatus.PENDING, response.getStatus());
                assertEquals(RequestSource.STUDENT_SOS, response.getSource());
                assertEquals(10.8700, response.getLatitude());
                assertEquals(106.8030, response.getLongitude());
                assertEquals("Nguyễn Thị Mẹ", response.getPrimaryContactName());
                assertEquals("0987654321", response.getPrimaryContactPhone());

                // Verify event published
                verify(eventPublisher, times(1)).publishEvent(any(SosAlertTriggeredEvent.class));

                // Verify audit log
                verify(systemLogService, times(1)).log(
                                eq(studentUser), eq("TRIGGER_SOS"), eq("SupportRequest"), eq(999),
                                eq(LogResult.SUCCESS), anyString());
        }

        @Test
        void triggerSosWithNullCoordinatesSucceeds() {
                when(studentRepository.findById(101)).thenReturn(Optional.of(student));
                when(supportRequestRepository.findByStudentAndIdempotencyKey(eq(student), anyString()))
                                .thenReturn(Optional.empty());
                when(supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                                eq(student), eq(RequestSource.STUDENT_SOS), any()))
                                .thenReturn(Optional.empty());
                when(emergencyContactRepository.findActiveByStudentId(101)).thenReturn(List.of());

                when(supportRequestRepository.saveAndFlush(any(SupportRequest.class))).thenAnswer(invocation -> {
                        SupportRequest r = invocation.getArgument(0);
                        r.setRequestId(1001);
                        return r;
                });

                TriggerSosRequest request = TriggerSosRequest.builder()
                                .idempotencyKey("uuid-no-gps")
                                .latitude(null)
                                .longitude(null)
                                .build();

                SosResponse response = sosService.triggerSos(studentUser, request);

                assertNotNull(response);
                assertEquals(1001, response.getRequestId());
                assertNull(response.getLatitude());
                assertNull(response.getLongitude());
                assertNull(response.getPrimaryContactName());
                assertNull(response.getPrimaryContactPhone());
        }

        @Test
        void triggerSosDuplicateIdempotencyKeyReturnsExistingRecord() {
                when(studentRepository.findById(101)).thenReturn(Optional.of(student));
                when(emergencyContactRepository.findActiveByStudentId(101)).thenReturn(List.of(primaryContact));

                SupportRequest existing = SupportRequest.builder()
                                .requestId(555)
                                .requestCode("SOS-20261103-EXIST1")
                                .idempotencyKey("duplicate-key")
                                .status(RequestStatus.PENDING)
                                .source(RequestSource.STUDENT_SOS)
                                .student(student)
                                .latitude(10.8700)
                                .longitude(106.8030)
                                .build();

                when(supportRequestRepository.findByStudentAndIdempotencyKey(student, "duplicate-key"))
                                .thenReturn(Optional.of(existing));

                TriggerSosRequest request = TriggerSosRequest.builder()
                                .idempotencyKey("duplicate-key")
                                .build();

                SosResponse response = sosService.triggerSos(studentUser, request);

                assertEquals(555, response.getRequestId());
                assertEquals("SOS-20261103-EXIST1", response.getRequestCode());
                // Should not save new record
                verify(supportRequestRepository, never()).saveAndFlush(any(SupportRequest.class));
                verify(eventPublisher, never()).publishEvent(any());
        }

        @Test
        void triggerSosWithinFiveSecondsDebounceReturnsExistingActiveSos() {
                when(studentRepository.findById(101)).thenReturn(Optional.of(student));
                when(supportRequestRepository.findByStudentAndIdempotencyKey(eq(student), eq("new-key")))
                                .thenReturn(Optional.empty());
                when(emergencyContactRepository.findActiveByStudentId(101)).thenReturn(List.of(primaryContact));

                SupportRequest recent = SupportRequest.builder()
                                .requestId(777)
                                .requestCode("SOS-20261103-RECENT")
                                .status(RequestStatus.PENDING)
                                .source(RequestSource.STUDENT_SOS)
                                .student(student)
                                .build();
                recent.setCreatedAt(LocalDateTime.now().minusSeconds(2));

                when(supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                                eq(student), eq(RequestSource.STUDENT_SOS), any()))
                                .thenReturn(Optional.of(recent));

                TriggerSosRequest request = TriggerSosRequest.builder()
                                .idempotencyKey("new-key")
                                .build();

                SosResponse response = sosService.triggerSos(studentUser, request);

                assertEquals(777, response.getRequestId());
                assertEquals("SOS-20261103-RECENT", response.getRequestCode());
                verify(supportRequestRepository, never()).saveAndFlush(any(SupportRequest.class));
        }

        @Test
        void triggerSosHandlesConcurrentDataIntegrityViolation() {
                when(studentRepository.findById(101)).thenReturn(Optional.of(student));
                when(emergencyContactRepository.findActiveByStudentId(101)).thenReturn(List.of(primaryContact));

                // First check returns empty
                when(supportRequestRepository.findByStudentAndIdempotencyKey(student, "concurrent-key"))
                                .thenReturn(Optional.empty()) // First check before insert
                                .thenReturn(Optional.of(SupportRequest.builder() // Catch block lookup
                                                .requestId(888)
                                                .requestCode("SOS-20261103-CONCUR")
                                                .status(RequestStatus.PENDING)
                                                .source(RequestSource.STUDENT_SOS)
                                                .student(student)
                                                .build()));

                when(supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                                eq(student), eq(RequestSource.STUDENT_SOS), any()))
                                .thenReturn(Optional.empty());

                when(supportRequestRepository.saveAndFlush(any(SupportRequest.class)))
                                .thenThrow(new DataIntegrityViolationException("Duplicate key error"));

                TriggerSosRequest request = TriggerSosRequest.builder()
                                .idempotencyKey("concurrent-key")
                                .build();

                SosResponse response = sosService.triggerSos(studentUser, request);

                assertNotNull(response);
                assertEquals(888, response.getRequestId());
                assertEquals("SOS-20261103-CONCUR", response.getRequestCode());
        }

        @Test
        void getActiveSosReturnsActiveEvent() {
                when(studentRepository.findById(101)).thenReturn(Optional.of(student));
                when(emergencyContactRepository.findActiveByStudentId(101)).thenReturn(List.of(primaryContact));

                SupportRequest active = SupportRequest.builder()
                                .requestId(123)
                                .requestCode("SOS-20261103-ACTIVE")
                                .status(RequestStatus.ACKNOWLEDGED)
                                .source(RequestSource.STUDENT_SOS)
                                .student(student)
                                .build();

                when(supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                                eq(student), eq(RequestSource.STUDENT_SOS), anyCollection()))
                                .thenReturn(Optional.of(active));

                SosResponse response = sosService.getActiveSos(studentUser);

                assertNotNull(response);
                assertEquals(123, response.getRequestId());
                assertEquals(RequestStatus.ACKNOWLEDGED, response.getStatus());
                assertEquals("Nguyễn Thị Mẹ", response.getPrimaryContactName());
        }

        @Test
        void getActiveSosReportsPrimaryContactDeliveryStatus() {
                when(studentRepository.findById(101)).thenReturn(Optional.of(student));
                when(emergencyContactRepository.findActiveByStudentId(101)).thenReturn(List.of(primaryContact));
                SupportRequest active = SupportRequest.builder()
                                .requestId(125)
                                .requestCode("SOS-20261210-FAILED")
                                .status(RequestStatus.NEED_RECONTACT)
                                .source(RequestSource.STUDENT_SOS)
                                .student(student)
                                .build();
                when(supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                                eq(student), eq(RequestSource.STUDENT_SOS), anyCollection()))
                                .thenReturn(Optional.of(active));
                com.se100.se100backend.entity.EmergencyAlert failed = com.se100.se100backend.entity.EmergencyAlert.builder()
                                .contact(primaryContact)
                                .deliveryStatus(com.se100.se100backend.enums.DeliveryStatus.FAILED)
                                .build();
                when(emergencyAlertRepository.findActiveContactAlertsWithUserByRequestId(125)).thenReturn(List.of(failed));

                assertEquals("FAILED", sosService.getActiveSos(studentUser).getPrimaryContactDelivery());

                when(emergencyAlertRepository.findActiveContactAlertsWithUserByRequestId(125)).thenReturn(List.of());
                assertEquals(null, sosService.getActiveSos(studentUser).getPrimaryContactDelivery());
        }

        @Test
        void getActiveSosReportsWhetherACounselorHasClaimedIt() {
                when(studentRepository.findById(101)).thenReturn(Optional.of(student));
                when(emergencyContactRepository.findActiveByStudentId(101)).thenReturn(List.of(primaryContact));
                // Báo người liên hệ thất bại: NEED_RECONTACT nhưng chưa có chuyên viên nào nhận
                SupportRequest unclaimed = SupportRequest.builder()
                                .requestId(124)
                                .requestCode("SOS-20261208-UNCLAIMED")
                                .status(RequestStatus.NEED_RECONTACT)
                                .source(RequestSource.STUDENT_SOS)
                                .student(student)
                                .build();
                when(supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                                eq(student), eq(RequestSource.STUDENT_SOS), anyCollection()))
                                .thenReturn(Optional.of(unclaimed));

                assertEquals(Boolean.FALSE, sosService.getActiveSos(studentUser).getAcknowledged());

                unclaimed.setAssignedTo(com.se100.se100backend.entity.Counselor.builder().counselorId(5).build());
                assertEquals(Boolean.TRUE, sosService.getActiveSos(studentUser).getAcknowledged());
        }

    @Test
    void getActiveSosReturnsNullWhenNoActiveEvent() {
        when(studentRepository.findById(101)).thenReturn(Optional.of(student));
        when(supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                eq(student), eq(RequestSource.STUDENT_SOS), anyCollection()))
                .thenReturn(Optional.empty());

        SosResponse response = sosService.getActiveSos(studentUser);

        assertNull(response);
    }

    @Test
    void addNoteSuccessfullySavesRequestUpdateAndDescription() {
        when(studentRepository.findById(101)).thenReturn(Optional.of(student));
        when(emergencyContactRepository.findActiveByStudentId(101)).thenReturn(List.of(primaryContact));

        SupportRequest active = SupportRequest.builder()
                .requestId(123)
                .requestCode("SOS-20261103-ACTIVE")
                .status(RequestStatus.PENDING)
                .source(RequestSource.STUDENT_SOS)
                .student(student)
                .description("Mô tả ban đầu")
                .build();

        when(supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                eq(student), eq(RequestSource.STUDENT_SOS), anyCollection()))
                .thenReturn(Optional.of(active));
        when(supportRequestRepository.saveAndFlush(any(SupportRequest.class))).thenAnswer(invocation -> invocation.getArgument(0));

        com.se100.se100backend.dto.sos.AddSosNoteRequest request = com.se100.se100backend.dto.sos.AddSosNoteRequest.builder()
                .content("Em đang ở toà B phòng 302")
                .isMisclick(false)
                .build();

        SosResponse response = sosService.addNote(studentUser, request);

        assertNotNull(response);
        verify(requestUpdateRepository).save(any());
        verify(supportRequestRepository).saveAndFlush(active);
        assertTrue(active.getDescription().contains("Em đang ở toà B phòng 302"));
    }

    @Test
    void cancelActiveSosRecordsMisclickNoteWithoutClosingCase() {
        when(studentRepository.findById(101)).thenReturn(Optional.of(student));
        when(emergencyContactRepository.findActiveByStudentId(101)).thenReturn(List.of(primaryContact));

        SupportRequest active = SupportRequest.builder()
                .requestId(123)
                .requestCode("SOS-20261103-ACTIVE")
                .status(RequestStatus.PENDING)
                .source(RequestSource.STUDENT_SOS)
                .student(student)
                .build();

        when(supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                eq(student), eq(RequestSource.STUDENT_SOS), anyCollection()))
                .thenReturn(Optional.of(active));
        when(supportRequestRepository.saveAndFlush(any(SupportRequest.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SosResponse response = sosService.cancelActiveSos(studentUser);

        assertNotNull(response);
        verify(requestUpdateRepository).save(any());
        // Status remains PENDING so it doesn't violate ck_req_close constraint
        assertEquals(RequestStatus.PENDING, active.getStatus());
        assertTrue(active.getDescription().contains("BÁO BẤM NHẦM"));
    }

    @Test
    void triggerSosUsesServerVnClockAndAttachesCoveringShiftAtT0() {
        java.time.Clock vn0900 = java.time.Clock.fixed(
                java.time.ZonedDateTime.of(2026, 12, 7, 9, 0, 0, 0, com.se100.se100backend.config.TimeConfig.DEFAULT_ZONE).toInstant(),
                com.se100.se100backend.config.TimeConfig.DEFAULT_ZONE);
        SosServiceImpl zonedService = new SosServiceImpl(
                supportRequestRepository, studentRepository, emergencyContactRepository, null,
                requestUpdateRepository, serviceHourRepository, dutyShiftRepository,
                systemLogService, eventPublisher, vn0900);

        User cUser = User.builder().userId(7).role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
        com.se100.se100backend.entity.Counselor primary = com.se100.se100backend.entity.Counselor.builder()
                .counselorId(7).user(cUser).fullName("ThS. Trực").build();
        com.se100.se100backend.entity.DutyShift shift = com.se100.se100backend.entity.DutyShift.builder()
                .shiftId(33).primaryCounselor(primary).build();

        when(studentRepository.findById(101)).thenReturn(Optional.of(student));
        when(supportRequestRepository.findByStudentAndIdempotencyKey(eq(student), anyString())).thenReturn(Optional.empty());
        when(supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                eq(student), eq(RequestSource.STUDENT_SOS), any())).thenReturn(Optional.empty());
        when(serviceHourRepository.findAllByOrderByDayOfWeekAsc()).thenReturn(List.of(
                com.se100.se100backend.entity.ServiceHour.builder()
                        .dayOfWeek(1).openTime(java.time.LocalTime.of(8, 0)).closeTime(java.time.LocalTime.of(17, 0)).build()));
        when(dutyShiftRepository.findCovering(LocalDateTime.of(2026, 12, 7, 9, 0))).thenReturn(List.of(shift));
        when(supportRequestRepository.saveAndFlush(any(SupportRequest.class))).thenAnswer(inv -> {
            SupportRequest r = inv.getArgument(0);
            r.setRequestId(701);
            return r;
        });

        // Client đồng hồ sai (+12 tiếng sang đêm), nhưng server VN là 09:00 sáng T2 -> vẫn phải là TRONG GIỜ & gắn shiftId=33
        TriggerSosRequest req = TriggerSosRequest.builder()
                .idempotencyKey("vn-clock-test")
                .triggeredAt(LocalDateTime.of(2026, 12, 7, 23, 30))
                .build();

        SosResponse res = zonedService.triggerSos(studentUser, req);

        assertEquals(701, res.getRequestId());
        verify(supportRequestRepository).saveAndFlush(argThat(r -> r.getShift() == shift && !Boolean.TRUE.equals(r.getIsOutOfHours())));
    }

    @Test
    void triggerSosHandlesConcurrentDifferentIdempotencyKeyViaActiveFallback() {
        when(studentRepository.findById(101)).thenReturn(Optional.of(student));
        when(emergencyContactRepository.findActiveByStudentId(101)).thenReturn(List.of(primaryContact));
        SupportRequest activeFromOtherDevice = SupportRequest.builder()
                .requestId(889).requestCode("SOS-20261207-RACE01")
                .status(RequestStatus.PENDING).source(RequestSource.STUDENT_SOS).student(student).build();
        when(supportRequestRepository.findByStudentAndIdempotencyKey(eq(student), eq("second-key")))
                .thenReturn(Optional.empty());
        when(supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                eq(student), eq(RequestSource.STUDENT_SOS), any()))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(activeFromOtherDevice));
        when(supportRequestRepository.saveAndFlush(any(SupportRequest.class)))
                .thenThrow(new DataIntegrityViolationException("uq_req_student_active_sos"));

        TriggerSosRequest req = TriggerSosRequest.builder()
                .idempotencyKey("second-key").latitude(10.87).longitude(106.80).build();

        SosResponse res = sosService.triggerSos(studentUser, req);

        assertEquals(889, res.getRequestId());
        assertEquals(10.87, activeFromOtherDevice.getLatitude());
        verify(supportRequestRepository).save(activeFromOtherDevice);
    }

    @Test
    void triggerSosOffHoursPopulatesNextServiceWindowAndDisplay() {
        java.time.Clock vn0600Tue = java.time.Clock.fixed(
                java.time.ZonedDateTime.of(2026, 12, 15, 6, 0, 0, 0, com.se100.se100backend.config.TimeConfig.DEFAULT_ZONE).toInstant(),
                com.se100.se100backend.config.TimeConfig.DEFAULT_ZONE);
        SosServiceImpl zonedService = new SosServiceImpl(
                supportRequestRepository, studentRepository, emergencyContactRepository, null,
                requestUpdateRepository, serviceHourRepository, dutyShiftRepository,
                systemLogService, eventPublisher, vn0600Tue);

        when(studentRepository.findById(101)).thenReturn(Optional.of(student));
        when(supportRequestRepository.findByStudentAndIdempotencyKey(eq(student), anyString())).thenReturn(Optional.empty());
        when(supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                eq(student), eq(RequestSource.STUDENT_SOS), any())).thenReturn(Optional.empty());
        // Thứ 3 bị tắt; Thứ 2 và Thứ 4 mở 08:00–17:00
        when(serviceHourRepository.findAllByOrderByDayOfWeekAsc()).thenReturn(List.of(
                com.se100.se100backend.entity.ServiceHour.builder()
                        .dayOfWeek(1).openTime(java.time.LocalTime.of(8, 0)).closeTime(java.time.LocalTime.of(17, 0)).build(),
                com.se100.se100backend.entity.ServiceHour.builder()
                        .dayOfWeek(3).openTime(java.time.LocalTime.of(8, 0)).closeTime(java.time.LocalTime.of(17, 0)).build()
        ));
        when(dutyShiftRepository.findCovering(any())).thenReturn(List.of());
        when(supportRequestRepository.saveAndFlush(any(SupportRequest.class))).thenAnswer(inv -> {
            SupportRequest r = inv.getArgument(0);
            r.setRequestId(702);
            return r;
        });

        SosResponse res = zonedService.triggerSos(studentUser, TriggerSosRequest.builder().idempotencyKey("off-hr-win").build());

        assertTrue(res.getOutOfHours());
        assertEquals("08:00 ngày mai (Thứ 4)", res.getNextServiceWindow());
        assertFalse(res.getServiceHoursDisplay().contains("Thứ 3"));
    }

    @Test
    void cancelActiveSosIsIdempotentWhenAlreadyReported() {
        when(studentRepository.findById(101)).thenReturn(Optional.of(student));
        when(emergencyContactRepository.findActiveByStudentId(101)).thenReturn(List.of(primaryContact));

        SupportRequest active = SupportRequest.builder()
                .requestId(124)
                .requestCode("SOS-20261215-IDEMP1")
                .status(RequestStatus.PENDING)
                .source(RequestSource.STUDENT_SOS)
                .student(student)
                .build();

        when(supportRequestRepository.findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
                eq(student), eq(RequestSource.STUDENT_SOS), anyCollection()))
                .thenReturn(Optional.of(active));
        when(requestUpdateRepository.existsByRequestRequestIdAndContentContaining(124, "[BÁO BẤM NHẦM / ĐÃ AN TOÀN]"))
                .thenReturn(true);

        SosResponse response = sosService.cancelActiveSos(studentUser);

        assertTrue(response.getMisclickReported());
        verify(requestUpdateRepository, never()).save(any());
        verify(supportRequestRepository, never()).saveAndFlush(any());
    }
}
