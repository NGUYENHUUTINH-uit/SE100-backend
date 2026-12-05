package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.report.*;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.ReportExport;
import com.se100.se100backend.entity.SystemConfig;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.repository.projection.AppointmentCounselorStatusCount;
import com.se100.se100backend.repository.projection.AppointmentStatusCount;
import com.se100.se100backend.repository.projection.IssueGroupStats;
import com.se100.se100backend.service.AppointmentExpirationService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReportServiceImplTest {

    @Mock private SupportRequestRepository supportRequestRepository;
    @Mock private SurveyResultRepository surveyResultRepository;
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private CounselorRepository counselorRepository;
    @Mock private SystemConfigRepository systemConfigRepository;
    @Mock private ReportExportRepository reportExportRepository;
    @Mock private UserRepository userRepository;
    @Mock private AppointmentExpirationService appointmentExpirationService;
    @Mock private SystemLogService systemLogService;

    private ReportServiceImpl reportService;

    private User counselorUser;
    private Counselor counselorEntity;
    private User adminUser;

    @BeforeEach
    void setUp() {
        reportService = new ReportServiceImpl(
                supportRequestRepository,
                surveyResultRepository,
                appointmentRepository,
                counselorRepository,
                systemConfigRepository,
                reportExportRepository,
                userRepository,
                appointmentExpirationService,
                systemLogService
        );
        counselorUser = User.builder()
                .userId(10)
                .username("counselor1")
                .role(UserRole.COUNSELOR)
                .status(UserStatus.ACTIVE)
                .build();
        counselorEntity = Counselor.builder()
                .counselorId(10)
                .user(counselorUser)
                .fullName("ThS. Nguyễn Thị Lan")
                .build();
        adminUser = User.builder()
                .userId(1)
                .username("admin")
                .role(UserRole.ADMIN)
                .status(UserStatus.ACTIVE)
                .build();
    }

    @Test
    void getSupportDemandReport_separatesUniqueStudentsFromTotalRequests_andVerifiesBounds() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 30);
        LocalDateTime expectedStart = LocalDateTime.of(2026, 11, 1, 0, 0);
        LocalDateTime expectedEnd = LocalDateTime.of(2026, 12, 1, 0, 0);

        when(systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID))
                .thenReturn(Optional.of(SystemConfig.builder().minAggregationThreshold(5).build()));
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselorEntity));
        when(supportRequestRepository.countDistinctStudentsInPeriod(expectedStart, expectedEnd)).thenReturn(2L);
        when(supportRequestRepository.countActiveNonFalseInPeriod(expectedStart, expectedEnd)).thenReturn(5L);
        when(surveyResultRepository.countByStatusInPeriod(SurveyResultStatus.COMPLETE, expectedStart, expectedEnd)).thenReturn(3L);
        when(supportRequestRepository.aggregateByIssueGroupInPeriod(expectedStart, expectedEnd))
                .thenReturn(List.of(new IssueGroupStats(IssueGroup.ACADEMIC, 5L, 2L)));

        SupportDemandReportResponse res = reportService.getSupportDemandReport(counselorUser, from, to);

        assertThat(res.getUniqueStudents()).isEqualTo(2L);
        assertThat(res.getTotalRequests()).isEqualTo(5L);
        assertThat(res.getCompletedSurveys()).isEqualTo(3L);
        assertThat(res.getMeta().getGeneratedBy()).isEqualTo("ThS. Nguyễn Thị Lan");
        assertThat(res.getMeta().getMinAggregationThreshold()).isEqualTo(5);

        verify(supportRequestRepository).countDistinctStudentsInPeriod(expectedStart, expectedEnd);
        verify(supportRequestRepository).countActiveNonFalseInPeriod(expectedStart, expectedEnd);
        verify(surveyResultRepository).countByStatusInPeriod(SurveyResultStatus.COMPLETE, expectedStart, expectedEnd);
    }

    @Test
    void getSupportDemandReport_suppressesByUniqueStudentsNotRequests_andHandlesSingleGroupComplement() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 12, 5);
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();

        when(systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID))
                .thenReturn(Optional.of(SystemConfig.builder().minAggregationThreshold(5).build()));
        when(supportRequestRepository.countDistinctStudentsInPeriod(start, end)).thenReturn(6L);
        when(supportRequestRepository.countActiveNonFalseInPeriod(start, end)).thenReturn(12L);
        when(surveyResultRepository.countByStatusInPeriod(SurveyResultStatus.COMPLETE, start, end)).thenReturn(1L);
        // ACADEMIC: 5 SV (6 lượt) -> HIỂN THỊ; FINANCIAL: 1 SV (6 lượt!) -> PHẢI ẨN vì uniqueStudentCount = 1 < 5
        when(supportRequestRepository.aggregateByIssueGroupInPeriod(start, end)).thenReturn(List.of(
                new IssueGroupStats(IssueGroup.ACADEMIC, 6L, 5L),
                new IssueGroupStats(IssueGroup.FINANCIAL, 6L, 1L)
        ));

        SupportDemandReportResponse res = reportService.getSupportDemandReport(adminUser, from, to);

        AggregatedCellDto academic = cellByCode(res, "ACADEMIC");
        AggregatedCellDto financial = cellByCode(res, "FINANCIAL");
        AggregatedCellDto relationship = cellByCode(res, "RELATIONSHIP");

        assertThat(academic.isSuppressed()).isFalse();
        assertThat(academic.getValue()).isEqualTo(6L);
        assertThat(academic.getUniqueStudents()).isEqualTo(5L);

        assertThat(financial.isSuppressed()).isTrue();
        assertThat(financial.getValue()).isNull();
        assertThat(financial.getUniqueStudents()).isNull();

        assertThat(relationship.isSuppressed()).isFalse();
        assertThat(relationship.getValue()).isEqualTo(0L);

        // Chỉ có 1 nhóm bị ẩn -> suppressedTotalRequests phải null để chống suy luận trực tiếp
        assertThat(res.getSuppressedGroupCount()).isEqualTo(1);
        assertThat(res.getSuppressedTotalRequests()).isNull();
        verify(supportRequestRepository, never()).countDistinctStudentsInSpecificIssueGroups(any(), any(), any());
    }

    @Test
    void getSupportDemandReport_includesUnspecifiedSosAndCombinedSuppressedTotalWhenSafe() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 12, 5);
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();

        when(systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID))
                .thenReturn(Optional.of(SystemConfig.builder().minAggregationThreshold(5).build()));
        when(supportRequestRepository.countDistinctStudentsInPeriod(start, end)).thenReturn(6L);
        when(supportRequestRepository.countActiveNonFalseInPeriod(start, end)).thenReturn(8L);
        when(surveyResultRepository.countByStatusInPeriod(SurveyResultStatus.COMPLETE, start, end)).thenReturn(0L);
        when(supportRequestRepository.aggregateByIssueGroupInPeriod(start, end)).thenReturn(List.of(
                new IssueGroupStats(IssueGroup.ACADEMIC, 3L, 3L),
                new IssueGroupStats(IssueGroup.FINANCIAL, 1L, 1L),
                new IssueGroupStats(null, 4L, 3L)
        ));
        when(supportRequestRepository.countDistinctStudentsInIssueGroupsAndNull(
                start, end, Set.of(IssueGroup.ACADEMIC, IssueGroup.FINANCIAL)))
                .thenReturn(6L); // Cộng gộp 6 SV >= 5 -> an toàn để hiển thị tổng nhóm gộp

        SupportDemandReportResponse res = reportService.getSupportDemandReport(adminUser, from, to);

        assertThat(res.getByIssueGroup()).hasSize(5);
        assertThat(cellByCode(res, "UNSPECIFIED").isSuppressed()).isTrue();
        assertThat(res.getSuppressedGroupCount()).isEqualTo(3);
        assertThat(res.getSuppressedTotalRequests()).isEqualTo(8L);
    }

    @Test
    void getSupportDemandReport_respectsDynamicThresholdAndHidesCombinedSumWhenStillBelowThreshold() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 30);
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();

        when(systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID))
                .thenReturn(Optional.of(SystemConfig.builder().minAggregationThreshold(3).build()));
        when(supportRequestRepository.countDistinctStudentsInPeriod(start, end)).thenReturn(5L);
        when(supportRequestRepository.countActiveNonFalseInPeriod(start, end)).thenReturn(7L);
        when(surveyResultRepository.countByStatusInPeriod(SurveyResultStatus.COMPLETE, start, end)).thenReturn(0L);
        when(supportRequestRepository.aggregateByIssueGroupInPeriod(start, end)).thenReturn(List.of(
                new IssueGroupStats(IssueGroup.ACADEMIC, 4L, 3L),      // 3 >= 3 -> hiện
                new IssueGroupStats(IssueGroup.RELATIONSHIP, 2L, 1L),  // 1 < 3 -> ẩn
                new IssueGroupStats(IssueGroup.FINANCIAL, 1L, 1L)      // 1 < 3 -> ẩn
        ));
        // Tổng hợp 2 nhóm ẩn chỉ có 2 SV duy nhất (< threshold 3) -> vẫn giữ null
        when(supportRequestRepository.countDistinctStudentsInSpecificIssueGroups(
                start, end, Set.of(IssueGroup.RELATIONSHIP, IssueGroup.FINANCIAL)))
                .thenReturn(2L);

        SupportDemandReportResponse res = reportService.getSupportDemandReport(adminUser, from, to);

        assertThat(cellByCode(res, "ACADEMIC").isSuppressed()).isFalse();
        assertThat(cellByCode(res, "ACADEMIC").getValue()).isEqualTo(4L);
        assertThat(cellByCode(res, "RELATIONSHIP").isSuppressed()).isTrue();
        assertThat(cellByCode(res, "FINANCIAL").isSuppressed()).isTrue();
        assertThat(res.getSuppressedGroupCount()).isEqualTo(2);
        assertThat(res.getSuppressedTotalRequests()).isNull();
    }

    @Test
    void getAppointmentsReport_buildsContinuousMonthlyBuckets_counselorRows_andSumInvariant() {
        LocalDate from = LocalDate.of(2026, 10, 15);
        LocalDate to = LocalDate.of(2026, 12, 5);
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();

        Counselor counselor2 = Counselor.builder().counselorId(11).fullName("ThS. Trần Minh An").build();
        when(counselorRepository.findAllActiveOrderByFullName()).thenReturn(List.of(counselorEntity, counselor2));

        when(appointmentRepository.countByStatusInPeriod(start, end)).thenReturn(List.of(
                new AppointmentStatusCount(AppointmentStatus.COMPLETED, 3L),
                new AppointmentStatusCount(AppointmentStatus.CANCELLED, 2L),
                new AppointmentStatusCount(AppointmentStatus.EXPIRED, 1L)
        ));
        // Tháng 10: 2 COMPLETED; Tháng 11: RỖNG; Tháng 12: 1 COMPLETED, 2 CANCELLED, 1 EXPIRED
        when(appointmentRepository.countByMonthAndStatusInPeriod(start, end)).thenReturn(List.of(
                new Object[]{2026, 10, AppointmentStatus.COMPLETED, 2L},
                new Object[]{2026, 12, AppointmentStatus.COMPLETED, 1L},
                new Object[]{2026, 12, AppointmentStatus.CANCELLED, 2L},
                new Object[]{2026, 12, AppointmentStatus.EXPIRED, 1L}
        ));
        when(appointmentRepository.countByCounselorAndStatusInPeriod(start, end)).thenReturn(List.of(
                new AppointmentCounselorStatusCount(10, "ThS. Nguyễn Thị Lan", AppointmentStatus.COMPLETED, 1L),
                new AppointmentCounselorStatusCount(10, "ThS. Nguyễn Thị Lan", AppointmentStatus.CANCELLED, 1L),
                new AppointmentCounselorStatusCount(11, "ThS. Trần Minh An", AppointmentStatus.COMPLETED, 2L),
                new AppointmentCounselorStatusCount(11, "ThS. Trần Minh An", AppointmentStatus.CANCELLED, 1L),
                new AppointmentCounselorStatusCount(11, "ThS. Trần Minh An", AppointmentStatus.EXPIRED, 1L)
        ));

        AppointmentsReportResponse res = reportService.getAppointmentsReport(adminUser, from, to, null);

        verify(appointmentExpirationService).expireOverdueAppointments();
        assertThat(res.getTotalAppointments()).isEqualTo(6L);
        assertThat(res.getByStatus()).hasSize(7);
        assertThat(res.getByStatus().get(AppointmentStatus.COMPLETED)).isEqualTo(3L);
        assertThat(res.getByStatus().get(AppointmentStatus.PENDING)).isEqualTo(0L);

        // byMonth phải liên tục đủ 3 tháng 10, 11 (toàn 0), 12
        assertThat(res.getByMonth()).extracting(MonthlyAppointmentsBucketDto::getMonth)
                .containsExactly("2026-10", "2026-11", "2026-12");
        assertThat(res.getByMonth().get(0).getTotal()).isEqualTo(2L);
        assertThat(res.getByMonth().get(1).getTotal()).isEqualTo(0L);
        assertThat(res.getByMonth().get(1).getByStatus()).hasSize(7);
        assertThat(res.getByMonth().get(2).getTotal()).isEqualTo(4L);

        // byCounselor sắp xếp giảm dần theo tổng: An (4) trước Lan (2)
        assertThat(res.getByCounselor()).extracting(CounselorAppointmentsRowDto::getCounselorId)
                .containsExactly(11, 10);

        // Kiểm tra bất biến cộng tổng
        long sumByStatus = res.getByStatus().values().stream().mapToLong(Long::longValue).sum();
        long sumByMonth = res.getByMonth().stream().mapToLong(MonthlyAppointmentsBucketDto::getTotal).sum();
        long sumByCounselor = res.getByCounselor().stream().mapToLong(CounselorAppointmentsRowDto::getTotal).sum();
        assertThat(sumByStatus).isEqualTo(6L);
        assertThat(sumByMonth).isEqualTo(6L);
        assertThat(sumByCounselor).isEqualTo(6L);
        assertThat(res.getAvailableCounselors()).hasSize(2);
    }

    @Test
    void getAppointmentsReport_filteredByCounselor_callsForCounselorQueries() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 31);
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();

        when(counselorRepository.existsById(10)).thenReturn(true);
        when(appointmentRepository.countByStatusInPeriodForCounselor(start, end, 10)).thenReturn(List.of());
        when(appointmentRepository.countByMonthAndStatusInPeriodForCounselor(start, end, 10)).thenReturn(List.of());
        when(appointmentRepository.countByCounselorAndStatusInPeriodForCounselor(start, end, 10)).thenReturn(List.of());
        when(counselorRepository.findAllActiveOrderByFullName()).thenReturn(List.of(counselorEntity));

        AppointmentsReportResponse res = reportService.getAppointmentsReport(counselorUser, from, to, 10);

        verify(appointmentExpirationService).expireOverdueForCounselor(10);
        verify(appointmentRepository).countByStatusInPeriodForCounselor(start, end, 10);
        verify(appointmentRepository, never()).countByStatusInPeriod(any(), any());
        assertThat(res.getTotalAppointments()).isZero();
        assertThat(res.getByMonth()).hasSize(1);
    }

    @Test
    void validationErrors_throwExpectedAppExceptions() {
        LocalDate d1 = LocalDate.of(2026, 12, 10);
        LocalDate d2 = LocalDate.of(2026, 12, 1);

        assertThatThrownBy(() -> reportService.getSupportDemandReport(adminUser, d1, d2))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.REPORT_PERIOD_INVALID);

        assertThatThrownBy(() -> reportService.getSupportDemandReport(adminUser, null, d1))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.REPORT_PERIOD_INVALID);

        assertThatThrownBy(() -> reportService.getAppointmentsReport(
                adminUser, LocalDate.of(2020, 1, 1), LocalDate.of(2024, 1, 1), null))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.REPORT_PERIOD_TOO_LARGE);

        when(counselorRepository.existsById(999)).thenReturn(false);
        assertThatThrownBy(() -> reportService.getAppointmentsReport(adminUser, d2, d1, 999))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.COUNSELOR_NOT_FOUND);
    }

    @Test
    void recordExport_savesReportExportAndWritesSystemLog_andBlocksAdminOnRestrictedTypes() {
        CreateReportExportRequest req = CreateReportExportRequest.builder()
                .reportType(ReportType.SUPPORT_DEMAND)
                .periodFrom(LocalDate.of(2026, 11, 1))
                .periodTo(LocalDate.of(2026, 12, 5))
                .format(ReportFormat.PDF)
                .build();

        when(userRepository.getReferenceById(10)).thenReturn(counselorUser);
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselorEntity));
        when(reportExportRepository.save(any(ReportExport.class))).thenAnswer(inv -> {
            ReportExport entity = inv.getArgument(0);
            entity.setExportId(42);
            entity.setCreatedAt(LocalDateTime.of(2026, 12, 5, 14, 0));
            return entity;
        });

        ReportExportResponse res = reportService.recordExport(counselorUser, req);

        assertThat(res.getExportId()).isEqualTo(42);
        assertThat(res.getReportType()).isEqualTo(ReportType.SUPPORT_DEMAND);
        assertThat(res.getFormat()).isEqualTo(ReportFormat.PDF);
        assertThat(res.getExportedBy()).isEqualTo("ThS. Nguyễn Thị Lan");

        ArgumentCaptor<ReportExport> exportCaptor = ArgumentCaptor.forClass(ReportExport.class);
        verify(reportExportRepository).save(exportCaptor.capture());
        assertThat(exportCaptor.getValue().getPeriodFrom()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(exportCaptor.getValue().getPeriodTo()).isEqualTo(LocalDate.of(2026, 12, 5));

        verify(systemLogService).log(
                eq(counselorUser),
                eq(ReportServiceImpl.ACTION_EXPORT_REPORT),
                eq(ReportServiceImpl.TARGET_ENTITY_REPORT_EXPORT),
                eq(42),
                eq(LogResult.SUCCESS),
                contains("SUPPORT_DEMAND")
        );

        CreateReportExportRequest restricted = CreateReportExportRequest.builder()
                .reportType(ReportType.ACTIVE_PROFILES)
                .periodFrom(LocalDate.of(2026, 11, 1))
                .periodTo(LocalDate.of(2026, 12, 5))
                .format(ReportFormat.PDF)
                .build();

        assertThatThrownBy(() -> reportService.recordExport(adminUser, restricted))
                .isInstanceOf(AccessDeniedException.class);

        CreateReportExportRequest restrictedEmergency = CreateReportExportRequest.builder()
                .reportType(ReportType.EMERGENCY_ALERTS)
                .periodFrom(LocalDate.of(2026, 11, 1))
                .periodTo(LocalDate.of(2026, 12, 5))
                .format(ReportFormat.PDF)
                .build();

        assertThatThrownBy(() -> reportService.recordExport(adminUser, restrictedEmergency))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void periodBoundaries_singleDay_crossYear_andExact36MonthsAllowed() {
        // 1 ngày duy nhất
        LocalDate singleDay = LocalDate.of(2026, 12, 5);
        when(systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)).thenReturn(Optional.empty());
        SupportDemandReportResponse oneDayDemand = reportService.getSupportDemandReport(adminUser, singleDay, singleDay);
        assertThat(oneDayDemand.getMeta().getMinAggregationThreshold()).isEqualTo(5);
        verify(supportRequestRepository).countActiveNonFalseInPeriod(
                LocalDateTime.of(2026, 12, 5, 0, 0),
                LocalDateTime.of(2026, 12, 6, 0, 0));

        // Giao năm 2025-11 -> 2026-02
        AppointmentsReportResponse crossYear = reportService.getAppointmentsReport(
                adminUser, LocalDate.of(2025, 11, 15), LocalDate.of(2026, 2, 10), null);
        assertThat(crossYear.getByMonth()).extracting(MonthlyAppointmentsBucketDto::getMonth)
                .containsExactly("2025-11", "2025-12", "2026-01", "2026-02");

        // Đúng 36 tháng (01/2024..12/2026 -> span = 35 -> được phép)
        AppointmentsReportResponse maxAllowed = reportService.getAppointmentsReport(
                adminUser, LocalDate.of(2024, 1, 1), LocalDate.of(2026, 12, 31), null);
        assertThat(maxAllowed.getByMonth()).hasSize(36);
        assertThat(maxAllowed.getByMonth().get(0).getMonth()).isEqualTo("2024-01");
        assertThat(maxAllowed.getByMonth().get(35).getMonth()).isEqualTo("2026-12");

        // Quá 36 tháng (12/2023..12/2026 -> span = 36 -> bị chặn 7003)
        assertThatThrownBy(() -> reportService.getAppointmentsReport(
                adminUser, LocalDate.of(2023, 12, 1), LocalDate.of(2026, 12, 31), null))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.REPORT_PERIOD_TOO_LARGE);
    }

    @Test
    void listActiveCounselors_returnsMappedOptions() {
        Counselor c2 = Counselor.builder().counselorId(11).fullName("ThS. Trần Minh An").build();
        when(counselorRepository.findAllActiveOrderByFullName()).thenReturn(List.of(counselorEntity, c2));

        List<CounselorOptionDto> options = reportService.listActiveCounselors();

        assertThat(options).containsExactly(
                CounselorOptionDto.builder().counselorId(10).fullName("ThS. Nguyễn Thị Lan").build(),
                CounselorOptionDto.builder().counselorId(11).fullName("ThS. Trần Minh An").build()
        );
    }

    private AggregatedCellDto cellByCode(SupportDemandReportResponse res, String code) {
        return res.getByIssueGroup().stream()
                .filter(c -> code.equals(c.getCode()))
                .findFirst()
                .orElseThrow();
    }
}
