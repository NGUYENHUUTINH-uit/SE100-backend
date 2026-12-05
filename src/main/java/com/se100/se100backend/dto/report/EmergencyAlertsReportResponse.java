package com.se100.se100backend.dto.report;

import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.util.List;
import java.util.Map;

/**
 * Báo cáo cảnh báo khẩn cấp (SE1-47, UC-BC03, FR-49).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EmergencyAlertsReportResponse {
    ReportMetaDto meta;
    long totalEvents;
    Map<RequestSource, Long> bySource;
    Map<RequestStatus, Long> byStatus;
    /** Sự kiện SOS được đánh dấu bấm nhầm trong kỳ (vẫn được giữ lại, BR-10) */
    long falseSosCount;
    AlertDeliverySummaryDto alerts;
    /** Không bỏ sót sự kiện chưa hoàn tất: gồm cả sự kiện tạo trước kỳ nhưng vẫn còn mở */
    List<OpenEmergencyEventDto> openEvents;
}
