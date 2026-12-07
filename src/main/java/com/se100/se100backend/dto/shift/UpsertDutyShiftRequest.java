package com.se100.se100backend.dto.shift;

import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.time.LocalTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UpsertDutyShiftRequest {

    Integer shiftId;

    @NotNull(message = "Vui lòng chọn ngày trực")
    LocalDate shiftDate;

    @NotNull(message = "Vui lòng nhập giờ bắt đầu")
    LocalTime startTime;

    @NotNull(message = "Vui lòng nhập giờ kết thúc")
    LocalTime endTime;

    @NotNull(message = "Vui lòng chọn chuyên viên trực chính")
    Integer primaryCounselorId;

    @NotNull(message = "Vui lòng chọn chuyên viên dự phòng")
    Integer backupCounselorId;

    Integer escalationContactId;
}
