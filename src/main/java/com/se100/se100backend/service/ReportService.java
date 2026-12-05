package com.se100.se100backend.service;

import com.se100.se100backend.dto.report.AppointmentsReportResponse;
import com.se100.se100backend.dto.report.CounselorOptionDto;
import com.se100.se100backend.dto.report.CreateReportExportRequest;
import com.se100.se100backend.dto.report.ReportExportResponse;
import com.se100.se100backend.dto.report.SupportDemandReportResponse;
import com.se100.se100backend.entity.User;

import java.time.LocalDate;
import java.util.List;

public interface ReportService {

    /**
     * SE1-45 (FR-47, FR-52, BR-13, BR-14): Thống kê nhu cầu hỗ trợ theo kỳ,
     * tách số sinh viên duy nhất khỏi tổng lượt yêu cầu và gộp nhóm dưới ngưỡng ẩn danh.
     */
    SupportDemandReportResponse getSupportDemandReport(User actor, LocalDate periodFrom, LocalDate periodTo);

    /**
     * SE1-46 & SE1-75 (FR-48): Thống kê lịch hẹn theo trạng thái, theo từng tháng
     * trong kỳ và theo chuyên viên thực hiện.
     */
    AppointmentsReportResponse getAppointmentsReport(User actor, LocalDate periodFrom, LocalDate periodTo, Integer counselorId);

    /**
     * Danh sách chuyên viên dùng cho bộ lọc báo cáo lịch hẹn (COUNSELOR / ADMIN).
     */
    List<CounselorOptionDto> listActiveCounselors();

    /**
     * FR-51: Ghi nhận lượt xem / xuất PDF vào Report_Exports và System_Logs, không tạo URL công khai.
     */
    ReportExportResponse recordExport(User actor, CreateReportExportRequest request);
}
