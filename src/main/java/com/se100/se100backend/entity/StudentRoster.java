package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Danh sách sinh viên hợp lệ để kiểm tra khi đăng ký (FR-01).
 */
@Getter
@Setter
@Builder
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

    @CreationTimestamp
    @Column(name = "\"ImportedAt\"", updatable = false)
    LocalDateTime importedAt;

    public StudentRoster() {
    }

    public StudentRoster(Integer rosterId, String studentCode, String schoolEmail, String fullName, LocalDateTime importedAt) {
        this.rosterId = rosterId;
        this.studentCode = studentCode;
        this.schoolEmail = schoolEmail;
        this.fullName = fullName;
        this.importedAt = importedAt;
    }
}
