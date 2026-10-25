package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Hồ sơ sinh viên. Dùng chung khóa chính với Users (quan hệ 1-1, @MapsId).
 */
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

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"StudentID\"")
    User user;

    @NotBlank
    @Size(max = 50)
    @Column(name = "\"StudentCode\"", unique = true, nullable = false, length = 50)
    String studentCode;

    @NotBlank
    @Size(max = 150)
    @Column(name = "\"FullName\"", nullable = false, length = 150)
    String fullName;

    @Pattern(regexp = "^\\+?[0-9]{9,15}$", message = "Số điện thoại không hợp lệ")
    @Column(name = "\"PhoneNumber\"", length = 20)
    String phoneNumber;

    /** US21, US29: số đã xác minh */
    @Builder.Default
    @Column(name = "\"IsPhoneVerified\"", nullable = false)
    Boolean isPhoneVerified = false;

    @NotBlank
    @Email
    @Size(max = 255)
    @Column(name = "\"Email\"", unique = true, nullable = false, length = 255)
    String email;

    @Builder.Default
    @Column(name = "\"IsEmailVerified\"", nullable = false)
    Boolean isEmailVerified = false;

    @Past
    @Column(name = "\"DateOfBirth\"")
    LocalDate dateOfBirth;

    @Size(max = 20)
    @Column(name = "\"Gender\"", length = 20)
    String gender;

    @Size(max = 255)
    @Column(name = "\"University\"")
    String university;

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

    @Size(max = 500)
    @Column(name = "\"CurrentAddress\"", length = 500)
    String currentAddress;

    // ---------- Quan hệ ngược (One-to-Many) ----------

    @Builder.Default
    @OneToMany(mappedBy = "student")
    @OrderBy("priority ASC")
    List<EmergencyContact> emergencyContacts = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "student")
    List<StudentConsent> consents = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "student")
    List<SupportProfile> supportProfiles = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "student")
    List<Appointment> appointments = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "student")
    List<SupportRequest> supportRequests = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "student")
    List<SurveyResult> surveyResults = new ArrayList<>();

    public Student() {
    }

    public Student(Integer studentId, User user, String studentCode, String fullName, String phoneNumber,
                   Boolean isPhoneVerified, String email, Boolean isEmailVerified, LocalDate dateOfBirth,
                   String gender, String university, String faculty, String major, Integer admissionYear,
                   String currentAddress, List<EmergencyContact> emergencyContacts, List<StudentConsent> consents,
                   List<SupportProfile> supportProfiles, List<Appointment> appointments,
                   List<SupportRequest> supportRequests, List<SurveyResult> surveyResults) {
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
        this.emergencyContacts = emergencyContacts != null ? emergencyContacts : new ArrayList<>();
        this.consents = consents != null ? consents : new ArrayList<>();
        this.supportProfiles = supportProfiles != null ? supportProfiles : new ArrayList<>();
        this.appointments = appointments != null ? appointments : new ArrayList<>();
        this.supportRequests = supportRequests != null ? supportRequests : new ArrayList<>();
        this.surveyResults = surveyResults != null ? surveyResults : new ArrayList<>();
    }
}
