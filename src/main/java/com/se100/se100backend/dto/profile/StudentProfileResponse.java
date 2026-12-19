package com.se100.se100backend.dto.profile;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class StudentProfileResponse {
    Integer studentId;
    String studentCode;
    String fullName;
    String email;
    String personalEmail;
    String phoneNumber;
    Boolean isPhoneVerified;
    Boolean isEmailVerified;
    LocalDate dateOfBirth;
    String gender;
    String university;
    String faculty;
    String major;
    Integer admissionYear;
    String currentAddress;
    String avatarUrl;
}
