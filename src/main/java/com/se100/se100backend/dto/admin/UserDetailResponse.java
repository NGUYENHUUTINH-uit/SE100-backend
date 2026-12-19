package com.se100.se100backend.dto.admin;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.se100.se100backend.dto.LinkedStudentResponse;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Chi tiết tài khoản cho quản trị viên. Chỉ gồm thông tin định danh / liên lạc,
 * không có nội dung tham vấn (BR-11: admin không đọc ghi chú phiên).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class UserDetailResponse {

    Integer userId;
    String username;
    String fullName;
    String avatarUrl;
    UserRole role;
    UserStatus status;
    LocalDateTime createdAt;
    LocalDateTime updatedAt;
    LocalDateTime deletedAt;

    // ---------- COUNSELOR ----------
    String specialization;
    String internalPhone;
    Double averageRating;
    Long ratingCount;

    // ---------- STUDENT ----------
    String studentCode;
    String email;
    String personalEmail;
    Boolean isEmailVerified;
    String phoneNumber;
    Boolean isPhoneVerified;
    LocalDate dateOfBirth;
    String gender;
    String university;
    String faculty;
    String major;
    Integer admissionYear;
    String currentAddress;

    // ---------- CONTACT ----------
    List<LinkedStudentResponse> linkedStudents;
}
