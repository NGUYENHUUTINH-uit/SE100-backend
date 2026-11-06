package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Danh sách sinh viên hợp lệ để kiểm tra khi đăng ký (FR-01).
 * Đóng vai trò là bản trích xuất hồ sơ học vụ từ hệ thống Quản lý Đào tạo của nhà trường.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "\"Student_Roster\"")
public class StudentRoster {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"RosterID\"")
    Integer rosterId;

    @NotBlank
    @Size(max = 50)
    @Column(name = "\"StudentCode\"", unique = true, nullable = false, length = 50)
    String studentCode;

    @NotBlank
    @Email
    @Size(max = 255)
    @Column(name = "\"SchoolEmail\"", unique = true, nullable = false)
    String schoolEmail;

    @Size(max = 150)
    @Column(name = "\"FullName\"", length = 150)
    String fullName;

    @Past
    @Column(name = "\"DateOfBirth\"")
    LocalDate dateOfBirth;

    @Size(max = 20)
    @Column(name = "\"Gender\"", length = 20)
    String gender;

    @Pattern(regexp = "^\\+?[0-9]{9,15}$", message = "Số điện thoại không hợp lệ")
    @Column(name = "\"PhoneNumber\"", length = 20)
    String phoneNumber;

    @Size(max = 255)
    @Column(name = "\"Faculty\"")
    String faculty;

    @Size(max = 255)
    @Column(name = "\"Major\"")
    String major;

    @Min(1900)
    @Max(2100)
    @Column(name = "\"AdmissionYear\"")
    Integer admissionYear;

    @Size(max = 255)
    @Column(name = "\"University\"")
    String university;

    @Size(max = 500)
    @Column(name = "\"HomeAddress\"", length = 500)
    String homeAddress;

    @CreationTimestamp
    @Column(name = "\"ImportedAt\"", updatable = false)
    LocalDateTime importedAt;
}
