package com.se100.se100backend.service;

import com.se100.se100backend.dto.report.EmergencyAlertsReportResponse;
import com.se100.se100backend.entity.User;

import java.time.LocalDate;

/**
 * Báo cáo cảnh báo khẩn cấp (SE1-47, UC-BC03, FR-49): chỉ chuyên viên tâm lý được xem (BR-11).
 */
public interface EmergencyAlertReportService {

    EmergencyAlertsReportResponse getReport(User actor, LocalDate periodFrom, LocalDate periodTo);
}
