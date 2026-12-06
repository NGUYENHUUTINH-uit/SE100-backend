package com.se100.se100backend.dto.report;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.util.List;

/**
 * Báo cáo hồ sơ đang hỗ trợ (SE1-48, UC-BC04, FR-50): chuyên viên chỉ thấy hồ sơ mình phụ trách.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ActiveProfilesReportResponse {
    ReportMetaDto meta;
    long totalActive;
    /** Hồ sơ chưa có phiên tham vấn nào */
    long withoutSession;
    /** Đã quá ngày theo dõi tiếp theo */
    long overdueFollowUps;
    /** Có lịch theo dõi trong 7 ngày tới (tính cả hôm nay) */
    long dueWithin7Days;
    List<ActiveProfileRowDto> profiles;
}
