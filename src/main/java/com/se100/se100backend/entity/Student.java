package com.se100.se100backend.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;

@Getter
@Setter
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "\"Students\"")
public class Student extends BaseEntity {

    @Id
    @Column(name = "\"StudentID\"")
    Integer studentId;

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "\"StudentID\"")
    User user;

    @Column(name = "\"StudentCode\"", unique = true, nullable = false, length = 50)
    String studentCode;

    @Column(name = "\"FullName\"", nullable = false, length = 100)
    String fullName;

    @Column(name = "\"PhoneNumber\"", length = 20)
    String phoneNumber;

    @Builder.Default
    @Column(name = "\"IsPhoneVerified\"", nullable = false)
    Boolean isPhoneVerified = false;

    @Column(name = "\"Email\"", unique = true, nullable = false, length = 150)
    String email;

    @Builder.Default
    @Column(name = "\"IsEmailVerified\"", nullable = false)
    Boolean isEmailVerified = false;

    @Column(name = "\"DateOfBirth\"")
    LocalDate dateOfBirth;

    @Column(name = "\"Gender\"", length = 10)
    String gender;

    @Column(name = "\"University\"", length = 150)
    String university;

    @Column(name = "\"Faculty\"", length = 100)
    String faculty;

    @Column(name = "\"Major\"", length = 100)
    String major;

    @Column(name = "\"AdmissionYear\"")
    Integer admissionYear;

    @Column(name = "\"CurrentAddress\"", length = 255)
    String currentAddress;

    public Student() {
    }

    public Student(Integer studentId, User user, String studentCode, String fullName, String phoneNumber,
                   Boolean isPhoneVerified, String email, Boolean isEmailVerified, LocalDate dateOfBirth,
                   String gender, String university, String faculty, String major, Integer admissionYear,
                   String currentAddress) {
        this.studentId = studentId;
        this.user = user;
        this.studentCode = studentCode;
        this.fullName = fullName;
        this.phoneNumber = phoneNumber;
        this.isPhoneVerified = isPhoneVerified != null ? isPhoneVerified : false;
        this.email = email;
        this.isEmailVerified = isEmailVerified != null ? isEmailVerified : false;
        this.dateOfBirth = dateOfBirth;
        this.gender = gender;
        this.university = university;
        this.faculty = faculty;
        this.major = major;
        this.admissionYear = admissionYear;
        this.currentAddress = currentAddress;
    }
}
