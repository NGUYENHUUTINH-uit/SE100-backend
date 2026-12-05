package com.se100.se100backend.dto.report;

import com.se100.se100backend.enums.AppointmentStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CounselorAppointmentsRowDto {
    Integer counselorId;
    String fullName;
    long total;
    Map<AppointmentStatus, Long> byStatus;
}
