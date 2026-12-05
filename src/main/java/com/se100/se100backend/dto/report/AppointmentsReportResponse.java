package com.se100.se100backend.dto.report;

import com.se100.se100backend.enums.AppointmentStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AppointmentsReportResponse {
    ReportMetaDto meta;
    long totalAppointments;
    Map<AppointmentStatus, Long> byStatus;
    List<MonthlyAppointmentsBucketDto> byMonth;
    List<CounselorAppointmentsRowDto> byCounselor;
    List<CounselorOptionDto> availableCounselors;
}
