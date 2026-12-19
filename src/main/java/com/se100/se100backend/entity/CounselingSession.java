package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Phiên tham vấn (phần đầu). Nội dung lưu theo phiên bản ở Session_Note_Versions (US16, FR-25).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "\"Counseling_Sessions\"")
public class CounselingSession extends CreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"SessionID\"")
    Integer sessionId;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"AppointmentID\"", unique = true, nullable = false)
    Appointment appointment;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ProfileID\"", nullable = false)
    SupportProfile profile;

    /** DB có FK ghép (ProfileID, StudentID) -> Support_Profiles: phải là sinh viên của hồ sơ trên */
    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"StudentID\"", nullable = false)
    Student student;

    @NotNull
    @Column(name = "\"SessionTime\"", nullable = false)
    LocalDateTime sessionTime;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"CreatedBy\"", nullable = false, updatable = false)
    Counselor createdBy;

    @Column(name = "\"DeletedAt\"")
    LocalDateTime deletedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"FollowUpAppointmentID\"")
    Appointment followUpAppointment;

    @Builder.Default
    @OneToMany(mappedBy = "session")
    @OrderBy("version DESC")
    List<SessionNoteVersion> noteVersions = new ArrayList<>();
}
