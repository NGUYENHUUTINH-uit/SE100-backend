package com.se100.se100backend.dto.appointment;

import com.se100.se100backend.enums.AppointmentStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AppointmentResponse {

    Integer appointmentId;
    AppointmentStatus status;
    Integer counselorId;
    String counselorName;
    String counselorAvatarUrl;
    LocalDateTime startTime;
    LocalDateTime endTime;
    String location;
    String reason;
    String rescheduleNote;
    String cancelledReason;
    LocalDateTime confirmedAt;
    LocalDateTime cancelledAt;
    Boolean canRate;
    Integer myRatingStars;
    String myRatingComment;
    LocalDateTime createdAt;
}
