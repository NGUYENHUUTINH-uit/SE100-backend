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
import com.se100.se100backend.service.ReportService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

    static final String ACTION_EXPORT_REPORT = "EXPORT_REPORT";
    static final String TARGET_ENTITY_REPORT_EXPORT = "ReportExport";
    static final int DEFAULT_AGGREGATION_THRESHOLD = 5;
    static final long MAX_PERIOD_MONTHS_SPAN = 35;
    static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private static final List<AppointmentStatus> STATUS_ORDER = List.of(
            AppointmentStatus.PENDING,
            AppointmentStatus.CONFIRMED,
            AppointmentStatus.RESCHEDULE_REQUESTED,
            AppointmentStatus.CANCELLED,
            AppointmentStatus.COMPLETED,
            AppointmentStatus.NO_SHOW,
            AppointmentStatus.EXPIRED
    );

    private static final Map<IssueGroup, String> ISSUE_GROUP_LABELS = Map.of(
            IssueGroup.ACADEMIC, "Học tập",
            IssueGroup.RELATIONSHIP, "Quan hệ",
            IssueGroup.FINANCIAL, "Tài chính",
            IssueGroup.OTHER, "Khó khăn khác"
    );

    private static final List<IssueGroup> ISSUE_GROUP_ORDER = List.of(
            IssueGroup.ACADEMIC,
            IssueGroup.RELATIONSHIP,
            IssueGroup.FINANCIAL,
            IssueGroup.OTHER
    );

    private final SupportRequestRepository supportRequestRepository;
    private final SurveyResultRepository surveyResultRepository;
    private final AppointmentRepository appointmentRepository;
    private final CounselorRepository counselorRepository;
    private final SystemConfigRepository systemConfigRepository;
    private final ReportExportRepository reportExportRepository;
    private final UserRepository userRepository;
    private final AppointmentExpirationService appointmentExpirationService;
    private final SystemLogService systemLogService;

    @Override
    @Transactional(readOnly = true)
    public SupportDemandReportResponse getSupportDemandReport(User actor, LocalDate periodFrom, LocalDate periodTo) {
        validatePeriod(periodFrom, periodTo);

        LocalDateTime start = periodFrom.atStartOfDay();
        LocalDateTime endExclusive = periodTo.plusDays(1).atStartOfDay();
        int threshold = resolveThreshold();

        long uniqueStudents = supportRequestRepository.countDistinctStudentsInPeriod(start, endExclusive);
        long totalRequests = supportRequestRepository.countActiveNonFalseInPeriod(start, endExclusive);
        long completedSurveys = surveyResultRepository.countByStatusInPeriod(SurveyResultStatus.COMPLETE, start, endExclusive);

        Map<IssueGroup, IssueGroupStats> statsByGroup = new HashMap<>();
        for (IssueGroupStats stat : supportRequestRepository.aggregateByIssueGroupInPeriod(start, endExclusive)) {
            statsByGroup.put(stat.issueGroup(), stat);
        }

        List<AggregatedCellDto> cells = new ArrayList<>();
        Set<IssueGroup> suppressedGroups = EnumSet.noneOf(IssueGroup.class);
        boolean suppressedNull = false;
        int suppressedCount = 0;
        long suppressedRequestSum = 0L;

        for (IssueGroup group : ISSUE_GROUP_ORDER) {
            AggregatedCellDto cell = toAggregatedCell(
                    group.name(),
                    ISSUE_GROUP_LABELS.get(group),
                    statsByGroup.get(group),
                    threshold
            );
            cells.add(cell);
            if (cell.isSuppressed()) {
                suppressedGroups.add(group);
                suppressedCount++;
                suppressedRequestSum += statsByGroup.get(group).requestCount();
            }
        }

        IssueGroupStats unspecifiedStats = statsByGroup.get(null);
        if (unspecifiedStats != null && unspecifiedStats.requestCount() > 0) {
            AggregatedCellDto unspecifiedCell = toAggregatedCell(
                    "UNSPECIFIED",
                    "Chưa phân nhóm (SOS / Khẩn cấp)",
                    unspecifiedStats,
                    threshold
            );
            cells.add(unspecifiedCell);
            if (unspecifiedCell.isSuppressed()) {
                suppressedNull = true;
                suppressedCount++;
                suppressedRequestSum += unspecifiedStats.requestCount();
            }
        }

        Long suppressedTotalRequests = null;
        if (suppressedCount >= 2 && !suppressedGroups.isEmpty()) {
            long combinedUniqueStudents = suppressedNull
                    ? supportRequestRepository.countDistinctStudentsInIssueGroupsAndNull(start, endExclusive, suppressedGroups)
                    : supportRequestRepository.countDistinctStudentsInSpecificIssueGroups(start, endExclusive, suppressedGroups);
            if (combinedUniqueStudents >= threshold) {
                suppressedTotalRequests = suppressedRequestSum;
            }
        }

        return SupportDemandReportResponse.builder()
                .meta(buildMeta(ReportType.SUPPORT_DEMAND, periodFrom, periodTo, actor, threshold))
                .uniqueStudents(uniqueStudents)
                .totalRequests(totalRequests)
                .completedSurveys(completedSurveys)
                .byIssueGroup(cells)
                .suppressedGroupCount(suppressedCount)
                .suppressedTotalRequests(suppressedTotalRequests)
                .build();
    }

    @Override
    @Transactional
    public AppointmentsReportResponse getAppointmentsReport(User actor,
                                                            LocalDate periodFrom,
                                                            LocalDate periodTo,
                                                            Integer counselorId) {
        validatePeriod(periodFrom, periodTo);

        if (counselorId != null && !counselorRepository.existsById(counselorId)) {
            throw new AppException(ErrorCode.COUNSELOR_NOT_FOUND);
        }

        // Đồng bộ các lịch PENDING/RESCHEDULE_REQUESTED đã quá giờ thành EXPIRED trước khi thống kê
        if (counselorId != null) {
            appointmentExpirationService.expireOverdueForCounselor(counselorId);
        } else {
            appointmentExpirationService.expireOverdueAppointments();
        }

        LocalDateTime start = periodFrom.atStartOfDay();
        LocalDateTime endExclusive = periodTo.plusDays(1).atStartOfDay();

        List<AppointmentStatusCount> statusRows = counselorId != null
                ? appointmentRepository.countByStatusInPeriodForCounselor(start, endExclusive, counselorId)
                : appointmentRepository.countByStatusInPeriod(start, endExclusive);

        Map<AppointmentStatus, Long> byStatus = zeroStatusMap();
        long totalAppointments = 0L;
        for (AppointmentStatusCount row : statusRows) {
            byStatus.put(row.status(), row.count());
            totalAppointments += row.count();
        }

        List<Object[]> monthlyRows = counselorId != null
                ? appointmentRepository.countByMonthAndStatusInPeriodForCounselor(start, endExclusive, counselorId)
                : appointmentRepository.countByMonthAndStatusInPeriod(start, endExclusive);
        List<MonthlyAppointmentsBucketDto> byMonth = buildMonthlyBuckets(periodFrom, periodTo, monthlyRows);

        List<AppointmentCounselorStatusCount> counselorRows = counselorId != null
                ? appointmentRepository.countByCounselorAndStatusInPeriodForCounselor(start, endExclusive, counselorId)
                : appointmentRepository.countByCounselorAndStatusInPeriod(start, endExclusive);
        List<CounselorAppointmentsRowDto> byCounselor = buildCounselorRows(counselorRows);

        List<CounselorOptionDto> availableCounselors = listActiveCounselors();

        return AppointmentsReportResponse.builder()
                .meta(buildMeta(ReportType.APPOINTMENTS, periodFrom, periodTo, actor, null))
                .totalAppointments(totalAppointments)
                .byStatus(byStatus)
                .byMonth(byMonth)
                .byCounselor(byCounselor)
                .availableCounselors(availableCounselors)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CounselorOptionDto> listActiveCounselors() {
        return counselorRepository.findAllActiveOrderByFullName().stream()
                .map(c -> CounselorOptionDto.builder()
                        .counselorId(c.getCounselorId())
                        .fullName(c.getFullName())
                        .build())
                .toList();
    }

    @Override
    @Transactional
    public ReportExportResponse recordExport(User actor, CreateReportExportRequest request) {
        validatePeriod(request.getPeriodFrom(), request.getPeriodTo());

        if (actor.getRole() == UserRole.ADMIN
                && (request.getReportType() == ReportType.ACTIVE_PROFILES
                || request.getReportType() == ReportType.EMERGENCY_ALERTS)) {
            throw new AccessDeniedException("Quản trị viên chỉ được xuất báo cáo tổng hợp nhu cầu hỗ trợ và lịch hẹn");
        }

        User managedUser = userRepository.getReferenceById(actor.getUserId());
        ReportExport saved = reportExportRepository.save(ReportExport.builder()
                .user(managedUser)
                .reportType(request.getReportType())
                .periodFrom(request.getPeriodFrom())
                .periodTo(request.getPeriodTo())
                .format(request.getFormat())
                .build());

        String note = String.format("type=%s;period=%s..%s;format=%s",
                request.getReportType(), request.getPeriodFrom(), request.getPeriodTo(), request.getFormat());
        systemLogService.log(actor, ACTION_EXPORT_REPORT, TARGET_ENTITY_REPORT_EXPORT, saved.getExportId(),
                LogResult.SUCCESS, note);

        LocalDateTime exportedAt = saved.getCreatedAt() != null ? saved.getCreatedAt() : LocalDateTime.now(ZONE_VN);
        return ReportExportResponse.builder()
                .exportId(saved.getExportId())
                .reportType(saved.getReportType())
                .periodFrom(saved.getPeriodFrom())
                .periodTo(saved.getPeriodTo())
                .format(saved.getFormat())
                .exportedAt(exportedAt)
                .exportedBy(resolveActorDisplayName(actor))
                .build();
    }

    private void validatePeriod(LocalDate periodFrom, LocalDate periodTo) {
        if (periodFrom == null || periodTo == null || periodTo.isBefore(periodFrom)) {
            throw new AppException(ErrorCode.REPORT_PERIOD_INVALID);
        }
        long monthSpan = ChronoUnit.MONTHS.between(YearMonth.from(periodFrom), YearMonth.from(periodTo));
        if (monthSpan > MAX_PERIOD_MONTHS_SPAN) {
            throw new AppException(ErrorCode.REPORT_PERIOD_TOO_LARGE);
        }
    }

    private int resolveThreshold() {
        Integer configured = systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)
                .map(SystemConfig::getMinAggregationThreshold)
                .orElse(DEFAULT_AGGREGATION_THRESHOLD);
        return configured != null && configured >= 1 ? configured : DEFAULT_AGGREGATION_THRESHOLD;
    }

    private String resolveActorDisplayName(User actor) {
        if (actor == null) {
            return "Hệ thống";
        }
        if (actor.getRole() == UserRole.COUNSELOR && actor.getUserId() != null) {
            return counselorRepository.findById(actor.getUserId())
                    .map(Counselor::getFullName)
                    .filter(name -> !name.isBlank())
                    .orElse(actor.getUsername());
        }
        if (actor.getRole() == UserRole.ADMIN) {
            return "Quản trị viên (" + actor.getUsername() + ")";
        }
        return actor.getUsername();
    }

    private ReportMetaDto buildMeta(ReportType reportType,
                                    LocalDate periodFrom,
                                    LocalDate periodTo,
                                    User actor,
                                    Integer threshold) {
        return ReportMetaDto.builder()
                .reportType(reportType)
                .periodFrom(periodFrom)
                .periodTo(periodTo)
                .generatedAt(LocalDateTime.now(ZONE_VN))
                .generatedBy(resolveActorDisplayName(actor))
                .minAggregationThreshold(threshold)
                .build();
    }

    private AggregatedCellDto toAggregatedCell(String code, String label, IssueGroupStats stats, int threshold) {
        long reqs = stats != null ? stats.requestCount() : 0L;
        long uniq = stats != null ? stats.uniqueStudentCount() : 0L;
        // FR-52 / US39: ngưỡng ẩn danh xét theo số sinh viên duy nhất của từng nhóm
        boolean suppressed = reqs > 0 && uniq < threshold;
        return AggregatedCellDto.builder()
                .code(code)
                .label(label)
                .value(suppressed ? null : reqs)
                .uniqueStudents(suppressed ? null : uniq)
                .suppressed(suppressed)
                .build();
    }

    private List<MonthlyAppointmentsBucketDto> buildMonthlyBuckets(LocalDate periodFrom,
                                                                   LocalDate periodTo,
                                                                   List<Object[]> rawRows) {
        Map<YearMonth, Map<AppointmentStatus, Long>> countsByMonth = new HashMap<>();
        for (Object[] row : rawRows) {
            int year = ((Number) row[0]).intValue();
            int month = ((Number) row[1]).intValue();
            AppointmentStatus status = (AppointmentStatus) row[2];
            long count = ((Number) row[3]).longValue();
            countsByMonth
                    .computeIfAbsent(YearMonth.of(year, month), k -> zeroStatusMap())
                    .put(status, count);
        }

        List<MonthlyAppointmentsBucketDto> result = new ArrayList<>();
        YearMonth endMonth = YearMonth.from(periodTo);
        for (YearMonth ym = YearMonth.from(periodFrom); !ym.isAfter(endMonth); ym = ym.plusMonths(1)) {
            Map<AppointmentStatus, Long> statusMap = countsByMonth.getOrDefault(ym, zeroStatusMap());
            long total = statusMap.values().stream().mapToLong(Long::longValue).sum();
            result.add(MonthlyAppointmentsBucketDto.builder()
                    .month(String.format("%04d-%02d", ym.getYear(), ym.getMonthValue()))
                    .label(String.format("Thg %02d/%04d", ym.getMonthValue(), ym.getYear()))
                    .total(total)
                    .byStatus(statusMap)
                    .build());
        }
        return result;
    }

    private List<CounselorAppointmentsRowDto> buildCounselorRows(List<AppointmentCounselorStatusCount> rawRows) {
        Map<Integer, CounselorAppointmentsRowDto> grouped = new LinkedHashMap<>();
        for (AppointmentCounselorStatusCount row : rawRows) {
            CounselorAppointmentsRowDto acc = grouped.computeIfAbsent(row.counselorId(), id ->
                    CounselorAppointmentsRowDto.builder()
                            .counselorId(id)
                            .fullName(row.fullName())
                            .total(0L)
                            .byStatus(zeroStatusMap())
                            .build());
            acc.getByStatus().put(row.status(), row.count());
            acc.setTotal(acc.getTotal() + row.count());
        }

        return grouped.values().stream()
                .sorted(Comparator.comparingLong(CounselorAppointmentsRowDto::getTotal).reversed()
                        .thenComparing(CounselorAppointmentsRowDto::getFullName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static Map<AppointmentStatus, Long> zeroStatusMap() {
        Map<AppointmentStatus, Long> map = new EnumMap<>(AppointmentStatus.class);
        for (AppointmentStatus status : STATUS_ORDER) {
            map.put(status, 0L);
        }
        return map;
    }
}
