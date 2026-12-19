package com.se100.se100backend.dto.support;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ScheduleFromRequestDto {

    @NotNull(message = "Vui lòng chọn suất trống của chuyên viên")
    Integer availabilityId;

    @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
    String note;
}
