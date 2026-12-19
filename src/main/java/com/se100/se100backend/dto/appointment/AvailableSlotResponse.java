package com.se100.se100backend.dto.appointment;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * Suất còn trống hiển thị cho sinh viên chọn (US14).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AvailableSlotResponse {

    Integer availabilityId;
    Integer counselorId;
    String counselorName;
    String counselorAvatarUrl;
    String specialization;
    Boolean assignedToCurrentStudent;
    Double averageRating;
    Long ratingCount;
    LocalDateTime startTime;
    LocalDateTime endTime;
    String location;
}
