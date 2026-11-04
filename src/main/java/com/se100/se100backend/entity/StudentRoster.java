package com.se100.se100backend.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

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

    @Column(name = "\"StudentCode\"", nullable = false, length = 50)
    String studentCode;

    @Column(name = "\"SchoolEmail\"", nullable = false, length = 150)
    String schoolEmail;

    @Column(name = "\"FullName\"", length = 100)
    String fullName;

    @Builder.Default
    @Column(name = "\"ImportedAt\"", nullable = false)
    LocalDateTime importedAt = LocalDateTime.now();

    public StudentRoster() {
    }

    public StudentRoster(Integer rosterId, String studentCode, String schoolEmail, String fullName, LocalDateTime importedAt) {
        this.rosterId = rosterId;
        this.studentCode = studentCode;
        this.schoolEmail = schoolEmail;
        this.fullName = fullName;
        this.importedAt = importedAt != null ? importedAt : LocalDateTime.now();
    }
}
