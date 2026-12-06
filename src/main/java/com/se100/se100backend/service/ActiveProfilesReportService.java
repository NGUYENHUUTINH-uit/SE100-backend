package com.se100.se100backend.service;

import com.se100.se100backend.dto.report.ActiveProfilesReportResponse;
import com.se100.se100backend.entity.User;

/**
 * Báo cáo hồ sơ đang hỗ trợ (SE1-48, UC-BC04, FR-50).
 */
public interface ActiveProfilesReportService {

    /** Danh sách hồ sơ IN_PROGRESS do chính chuyên viên đang đăng nhập phụ trách (NFR-03) */
    ActiveProfilesReportResponse getReport(User counselor);
}
