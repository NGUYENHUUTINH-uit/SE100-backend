package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.report.AlertDeliverySummaryDto;
import com.se100.se100backend.dto.report.EmergencyAlertsReportResponse;
import com.se100.se100backend.dto.report.OpenEmergencyEventDto;
import com.se100.se100backend.dto.report.ReportMetaDto;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.DeliveryStatus;
import com.se100.se100backend.enums.ReportType;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.EmergencyAlertRepository;
import com.se100.se100backend.repository.SupportRequestRepository;
import com.se100.se100backend.service.EmergencyAlertReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class EmergencyAlertReportServiceImpl implements EmergencyAlertReportService {

    /** Sự kiện khẩn cấp gồm SOS của sinh viên và cảnh báo do chuyên viên khởi tạo (UC-KC01) */
    static final List<RequestSource> EMERGENCY_SOURCES = List.of(RequestSource.STUDENT_SOS, RequestSource.COUNSELOR_INITIATED);
    /** Chưa hoàn tất: chưa ai tiếp nhận, quá hạn hoặc cần liên hệ lại (FR-49) */
    static final List<RequestStatus> OPEN_STATUSES = List.of(RequestStatus.PENDING, RequestStatus.OVERDUE, RequestStatus.NEED_RECONTACT);
    static final long MAX_PERIOD_MONTHS_SPAN = 35; // cùng giới hạn với ReportServiceImpl
    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private final SupportRequestRepository supportRequestRepository;
    private final EmergencyAlertRepository emergencyAlertRepository;
    private final CounselorRepository counselorRepository;

    @Override
    @Transactional(readOnly = true)
    public EmergencyAlertsReportResponse getReport(User actor, LocalDate periodFrom, LocalDate periodTo) {
        validatePeriod(periodFrom, periodTo);
        LocalDateTime start = periodFrom.atStartOfDay();
        LocalDateTime endExclusive = periodTo.plusDays(1).atStartOfDay();

        Map<RequestSource, Long> bySource = zeroMap(RequestSource.class, EMERGENCY_SOURCES);
        Map<RequestStatus, Long> byStatus = zeroMap(RequestStatus.class, List.of(RequestStatus.values()));
        long totalEvents = 0;
        for (Object[] row : supportRequestRepository.countEmergencyBySourceAndStatus(EMERGENCY_SOURCES, start, endExclusive)) {
            long count = ((Number) row[2]).longValue();
            bySource.merge((RequestSource) row[0], count, Long::sum);
            byStatus.merge((RequestStatus) row[1], count, Long::sum);
            totalEvents += count;
        }

        return EmergencyAlertsReportResponse.builder()
                .meta(ReportMetaDto.builder()
                        .reportType(ReportType.EMERGENCY_ALERTS)
                        .periodFrom(periodFrom)
                        .periodTo(periodTo)
                        .generatedAt(LocalDateTime.now(ZONE_VN))
                        .generatedBy(displayName(actor))
                        .build())
                .totalEvents(totalEvents)
                .bySource(bySource)
                .byStatus(byStatus)
                .falseSosCount(supportRequestRepository.countFalseSosInPeriod(EMERGENCY_SOURCES, start, endExclusive))
                .alerts(alertSummary(start, endExclusive))
                .openEvents(openEvents(endExclusive))
                .build();
    }

    private AlertDeliverySummaryDto alertSummary(LocalDateTime start, LocalDateTime endExclusive) {
        Map<DeliveryStatus, Long> byDelivery = new EnumMap<>(DeliveryStatus.class);
        for (Object[] row : emergencyAlertRepository.countByDeliveryStatusInPeriod(start, endExclusive)) {
            byDelivery.put((DeliveryStatus) row[0], ((Number) row[1]).longValue());
        }
        long acknowledged = 0, canHelp = 0, cannotHelp = 0;
        List<Object[]> responses = emergencyAlertRepository.countResponsesInPeriod(start, endExclusive);
        if (!responses.isEmpty() && responses.get(0) != null) {
            Object[] row = responses.get(0);
            acknowledged = asLong(row[0]);
            canHelp = asLong(row[1]);
            cannotHelp = asLong(row[2]);
        }
        return AlertDeliverySummaryDto.builder()
                .totalAlerts(byDelivery.values().stream().mapToLong(Long::longValue).sum())
                .delivered(byDelivery.getOrDefault(DeliveryStatus.DELIVERED, 0L))
                .failed(byDelivery.getOrDefault(DeliveryStatus.FAILED, 0L))
                .pending(byDelivery.getOrDefault(DeliveryStatus.PENDING, 0L))
                .cancelled(byDelivery.getOrDefault(DeliveryStatus.CANCELLED, 0L))
                .blocked(byDelivery.getOrDefault(DeliveryStatus.BLOCKED, 0L))
                .recipientAcknowledged(acknowledged)
                .canHelp(canHelp)
                .cannotHelp(cannotHelp)
                .build();
    }

    /** FR-49: không lọc theo ngày bắt đầu, sự kiện tạo trước kỳ mà vẫn mở cũng phải hiện */
    private List<OpenEmergencyEventDto> openEvents(LocalDateTime endExclusive) {
        List<SupportRequest> events = supportRequestRepository.findOpenEmergencyEvents(EMERGENCY_SOURCES, OPEN_STATUSES, endExclusive);
        Map<Integer, Long> failedByRequest = new HashMap<>();
        if (!events.isEmpty()) {
            List<Integer> ids = events.stream().map(SupportRequest::getRequestId).toList();
            for (Object[] row : emergencyAlertRepository.countFailedByRequestIds(ids, DeliveryStatus.FAILED)) {
                failedByRequest.put(((Number) row[0]).intValue(), ((Number) row[1]).longValue());
            }
        }
        return events.stream()
                .map(r -> OpenEmergencyEventDto.builder()
                        .requestId(r.getRequestId())
                        .requestCode(r.getRequestCode())
                        .source(r.getSource())
                        .status(r.getStatus())
                        .createdAt(r.getCreatedAt())
                        .assignedCounselor(r.getAssignedTo() != null ? r.getAssignedTo().getFullName() : null)
                        .failedAlerts(failedByRequest.getOrDefault(r.getRequestId(), 0L))
                        .build())
                .toList();
    }

    private void validatePeriod(LocalDate periodFrom, LocalDate periodTo) {
        if (periodFrom == null || periodTo == null || periodTo.isBefore(periodFrom)) {
            throw new AppException(ErrorCode.REPORT_PERIOD_INVALID);
        }
        if (ChronoUnit.MONTHS.between(YearMonth.from(periodFrom), YearMonth.from(periodTo)) > MAX_PERIOD_MONTHS_SPAN) {
            throw new AppException(ErrorCode.REPORT_PERIOD_TOO_LARGE);
        }
    }

    private String displayName(User actor) {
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

    private static long asLong(Object value) {
        return value == null ? 0L : ((Number) value).longValue();
    }

    private static <E extends Enum<E>> Map<E, Long> zeroMap(Class<E> type, List<E> keys) {
        Map<E, Long> map = new EnumMap<>(type);
        keys.forEach(k -> map.put(k, 0L));
        return map;
    }
}
