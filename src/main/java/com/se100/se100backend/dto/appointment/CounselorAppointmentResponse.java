package com.se100.se100backend.dto.appointment;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.UserRole;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CounselorAppointmentResponse {

    Integer appointmentId;
    AppointmentStatus status;
    Integer profileId;
    Integer availabilityId;
    LocalDateTime startTime;
    LocalDateTime endTime;
    String location;
    String reason;
    String rescheduleNote;
    String cancelledReason;
    LocalDateTime cancelledAt;
    LocalDateTime confirmedAt;
    LocalDateTime createdAt;

    StudentSummaryDto student;
    CounselorSummaryDto counselor;
    CounselorSummaryDto substitute;

    @JsonProperty("isSubstituteForMe")
    boolean substituteForMe;

    UserRole cancelledByRole;
    Integer sessionId;
    boolean needsSessionNote;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class StudentSummaryDto {
        Integer studentId;
        String studentCode;
        String fullName;
        String avatarUrl;
        String faculty;
        String phoneNumber;
        Boolean isPhoneVerified;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class CounselorSummaryDto {
        Integer counselorId;
        String fullName;
        String avatarUrl;
    }
}
