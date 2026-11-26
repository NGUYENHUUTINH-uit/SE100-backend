package com.se100.se100backend.dto.supportprofile;

import com.se100.se100backend.enums.ProfileStatus;
import lombok.Builder;
import lombok.Value;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Value
@Builder
public class CounselorProfileListItemResponse {
    Integer profileId;
    Integer studentId;
    String studentCode;
    String fullName;
    String faculty;
    String major;
    String email;
    String phoneNumber;
    ProfileStatus status;
    LocalDate receivedDate;
    String summary;
    LocalDateTime lastSupportAt;
    LocalDate nextFollowUpDate;
    boolean needsRecontact;
    LocalDateTime updatedAt;
}
