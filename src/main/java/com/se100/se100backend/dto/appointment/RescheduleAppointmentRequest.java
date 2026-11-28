package com.se100.se100backend.dto.appointment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class RescheduleAppointmentRequest {

    @NotBlank(message = "Ghi chú đề nghị đổi lịch không được để trống")
    @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
    String rescheduleNote;
}
