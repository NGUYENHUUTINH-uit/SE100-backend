package com.se100.se100backend.dto.availability;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * Một khung giờ làm việc trong ngày; hệ thống chia thành các suất theo SessionDurationMinutes (FR-17).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CreateAvailabilityRequest {

    @NotNull(message = "Vui lòng nhập giờ bắt đầu")
    LocalDateTime startTime;

    @NotNull(message = "Vui lòng nhập giờ kết thúc")
    LocalDateTime endTime;

    /** Địa điểm tham vấn, ví dụ "Phòng A1.204" */
    @Size(max = 255)
    String location;
}
