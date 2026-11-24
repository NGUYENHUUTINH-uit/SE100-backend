package com.se100.se100backend.dto.availability;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AvailabilitySlotResponse {

    Integer availabilityId;
    LocalDateTime startTime;
    LocalDateTime endTime;
    String location;
    /** Đã có lịch hẹn hiệu lực (PENDING/CONFIRMED) */
    boolean booked;
}
