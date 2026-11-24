package com.se100.se100backend.dto.appointment;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class BookAppointmentRequest {

    @NotNull(message = "Vui lòng chọn suất tham vấn")
    Integer availabilityId;

    /** Lý do muốn tham vấn (không bắt buộc) */
    @Size(max = 1000, message = "Lý do tối đa 1000 ký tự")
    String reason;
}
