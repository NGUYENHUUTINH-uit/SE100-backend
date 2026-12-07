package com.se100.se100backend.dto.shift;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class MyDutyShiftResponse {
    Integer shiftId;
    LocalDate shiftDate;
    LocalDateTime startTime;
    LocalDateTime endTime;
    /** PRIMARY hoặc BACKUP */
    String role;
}
