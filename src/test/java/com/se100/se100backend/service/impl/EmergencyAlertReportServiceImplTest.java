package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.report.EmergencyAlertsReportResponse;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.DeliveryStatus;
import com.se100.se100backend.enums.ReportType;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.EmergencyAlertRepository;
import com.se100.se100backend.repository.SupportRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmergencyAlertReportServiceImplTest {

    private SupportRequestRepository supportRequestRepository;
    private EmergencyAlertRepository emergencyAlertRepository;
    private CounselorRepository counselorRepository;
    private EmergencyAlertReportServiceImpl service;

    private final User counselorUser = User.builder().userId(2).username("cv01")
            .role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
    private final LocalDate from = LocalDate.of(2026, 12, 1);
    private final LocalDate to = LocalDate.of(2026, 12, 5);

    @BeforeEach
    void setUp() {
        supportRequestRepository = mock(SupportRequestRepository.class);
        emergencyAlertRepository = mock(EmergencyAlertRepository.class);
        counselorRepository = mock(CounselorRepository.class);
        service = new EmergencyAlertReportServiceImpl(supportRequestRepository, emergencyAlertRepository, counselorRepository);
        when(counselorRepository.findById(2)).thenReturn(Optional.of(Counselor.builder().counselorId(2).fullName("ThS. Lê Minh").build()));
    }

    private static List<Object[]> rows(Object[]... rows) {
        return List.of(rows);
    }

    @Test
    void aggregatesEventsAlertsAndResponses() {
        when(supportRequestRepository.countEmergencyBySourceAndStatus(anyCollection(), any(), any())).thenReturn(rows(
                new Object[]{RequestSource.STUDENT_SOS, RequestStatus.CLOSED, 3L},
                new Object[]{RequestSource.STUDENT_SOS, RequestStatus.PENDING, 1L},
                new Object[]{RequestSource.COUNSELOR_INITIATED, RequestStatus.NEED_RECONTACT, 2L}));
        when(supportRequestRepository.countFalseSosInPeriod(anyCollection(), any(), any())).thenReturn(1L);
        when(emergencyAlertRepository.countByDeliveryStatusInPeriod(any(), any())).thenReturn(rows(
                new Object[]{DeliveryStatus.DELIVERED, 4L},
                new Object[]{DeliveryStatus.FAILED, 2L},
                new Object[]{DeliveryStatus.CANCELLED, 1L}));
        when(emergencyAlertRepository.countResponsesInPeriod(any(), any())).thenReturn(rows(new Object[]{3L, 2L, 1L}));
        when(supportRequestRepository.findOpenEmergencyEvents(anyCollection(), anyCollection(), any())).thenReturn(List.of());

        EmergencyAlertsReportResponse report = service.getReport(counselorUser, from, to);

        assertThat(report.getTotalEvents()).isEqualTo(6);
        assertThat(report.getBySource()).containsEntry(RequestSource.STUDENT_SOS, 4L)
                .containsEntry(RequestSource.COUNSELOR_INITIATED, 2L)
                .doesNotContainKey(RequestSource.NORMAL);
        assertThat(report.getByStatus()).containsEntry(RequestStatus.CLOSED, 3L)
                .containsEntry(RequestStatus.PENDING, 1L)
                .containsEntry(RequestStatus.NEED_RECONTACT, 2L)
                .containsEntry(RequestStatus.OVERDUE, 0L);
        assertThat(report.getFalseSosCount()).isEqualTo(1);
        assertThat(report.getAlerts().getTotalAlerts()).isEqualTo(7);
        assertThat(report.getAlerts().getDelivered()).isEqualTo(4);
        assertThat(report.getAlerts().getFailed()).isEqualTo(2);
        assertThat(report.getAlerts().getBlocked()).isZero();
        assertThat(report.getAlerts().getRecipientAcknowledged()).isEqualTo(3);
        assertThat(report.getAlerts().getCanHelp()).isEqualTo(2);
        assertThat(report.getAlerts().getCannotHelp()).isEqualTo(1);
        assertThat(report.getMeta().getReportType()).isEqualTo(ReportType.EMERGENCY_ALERTS);
        assertThat(report.getMeta().getGeneratedBy()).isEqualTo("ThS. Lê Minh");
        // Kỳ tính đến hết ngày cuối: [01/12 00:00, 06/12 00:00)
        verify(supportRequestRepository).countEmergencyBySourceAndStatus(anyCollection(),
                eq(LocalDateTime.of(2026, 12, 1, 0, 0)), eq(LocalDateTime.of(2026, 12, 6, 0, 0)));
    }

    @Test
    void openEvents_includeFailedAlertCountWithoutStudentIdentity() {
        SupportRequest open = SupportRequest.builder().requestId(11).requestCode("SOS-0011")
                .source(RequestSource.STUDENT_SOS).status(RequestStatus.OVERDUE)
                .assignedTo(Counselor.builder().fullName("ThS. Lê Minh").build()).build();
        open.setCreatedAt(LocalDateTime.of(2026, 11, 28, 22, 10)); // tạo trước kỳ nhưng vẫn còn mở
        SupportRequest unassigned = SupportRequest.builder().requestId(12).requestCode("SOS-0012")
                .source(RequestSource.STUDENT_SOS).status(RequestStatus.PENDING).build();
        when(supportRequestRepository.countEmergencyBySourceAndStatus(anyCollection(), any(), any())).thenReturn(List.of());
        when(emergencyAlertRepository.countByDeliveryStatusInPeriod(any(), any())).thenReturn(List.of());
        when(emergencyAlertRepository.countResponsesInPeriod(any(), any())).thenReturn(List.of());
        when(supportRequestRepository.findOpenEmergencyEvents(anyCollection(), anyCollection(), any()))
                .thenReturn(List.of(open, unassigned));
        when(emergencyAlertRepository.countFailedByRequestIds(anyCollection(), eq(DeliveryStatus.FAILED)))
                .thenReturn(rows(new Object[]{11, 2L}));

        EmergencyAlertsReportResponse report = service.getReport(counselorUser, from, to);

        assertThat(report.getOpenEvents()).hasSize(2);
        assertThat(report.getOpenEvents().get(0).getRequestCode()).isEqualTo("SOS-0011");
        assertThat(report.getOpenEvents().get(0).getFailedAlerts()).isEqualTo(2);
        assertThat(report.getOpenEvents().get(0).getAssignedCounselor()).isEqualTo("ThS. Lê Minh");
        assertThat(report.getOpenEvents().get(1).getFailedAlerts()).isZero();
        assertThat(report.getOpenEvents().get(1).getAssignedCounselor()).isNull();
        assertThat(report.getAlerts().getTotalAlerts()).isZero();
    }

    @Test
    void noOpenEvents_skipsFailedAlertQuery() {
        when(supportRequestRepository.countEmergencyBySourceAndStatus(anyCollection(), any(), any())).thenReturn(List.of());
        when(emergencyAlertRepository.countByDeliveryStatusInPeriod(any(), any())).thenReturn(List.of());
        when(emergencyAlertRepository.countResponsesInPeriod(any(), any())).thenReturn(List.of());
        when(supportRequestRepository.findOpenEmergencyEvents(anyCollection(), anyCollection(), any())).thenReturn(List.of());

        EmergencyAlertsReportResponse report = service.getReport(counselorUser, from, to);

        assertThat(report.getTotalEvents()).isZero();
        assertThat(report.getOpenEvents()).isEmpty();
        verify(emergencyAlertRepository, never()).countFailedByRequestIds(anyCollection(), any());
    }

    @Test
    void rejectsInvalidPeriods() {
        assertThatThrownBy(() -> service.getReport(counselorUser, to, from))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.REPORT_PERIOD_INVALID);
        assertThatThrownBy(() -> service.getReport(counselorUser, null, to))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.REPORT_PERIOD_INVALID);
        assertThatThrownBy(() -> service.getReport(counselorUser, LocalDate.of(2023, 1, 1), to))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.REPORT_PERIOD_TOO_LARGE);
    }
}
