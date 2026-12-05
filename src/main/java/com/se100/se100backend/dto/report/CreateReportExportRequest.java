package com.se100.se100backend.dto.report;

import com.se100.se100backend.enums.ReportFormat;
import com.se100.se100backend.enums.ReportType;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CreateReportExportRequest {

    @NotNull(message = "Vui lòng chọn loại báo cáo")
    ReportType reportType;

    @NotNull(message = "Vui lòng chọn ngày bắt đầu kỳ dữ liệu")
    LocalDate periodFrom;

    @NotNull(message = "Vui lòng chọn ngày kết thúc kỳ dữ liệu")
    LocalDate periodTo;

    @NotNull(message = "Vui lòng chọn định dạng xuất báo cáo")
    ReportFormat format;
}
