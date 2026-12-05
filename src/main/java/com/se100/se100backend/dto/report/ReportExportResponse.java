package com.se100.se100backend.dto.report;

import com.se100.se100backend.enums.ReportFormat;
import com.se100.se100backend.enums.ReportType;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ReportExportResponse {
    Integer exportId;
    ReportType reportType;
    LocalDate periodFrom;
    LocalDate periodTo;
    ReportFormat format;
    LocalDateTime exportedAt;
    String exportedBy;
}
