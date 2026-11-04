package com.se100.se100backend.entity;

import com.se100.se100backend.enums.ProfileStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Hồ sơ hỗ trợ. Một sinh viên có thể có nhiều hồ sơ cùng lúc (quyết định số 5).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "\"Support_Profiles\"",
        indexes = {
                @Index(name = "idx_support_profiles_student_status", columnList = "\"StudentID\", \"Status\""),
                @Index(name = "idx_support_profiles_counselor_status", columnList = "\"AssignedCounselorID\", \"Status\"")
        }
)
public class SupportProfile extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ProfileID\"")
    Integer profileId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"StudentID\"", nullable = false)
    Student student;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"AssignedCounselorID\"", nullable = false)
    Counselor assignedCounselor;

    @NotNull
    @Column(name = "\"ReceivedDate\"", nullable = false)
    LocalDate receivedDate;

    @Builder.Default
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"Status\"", nullable = false)
    ProfileStatus status = ProfileStatus.IN_PROGRESS;

    @Column(name = "\"Summary\"", columnDefinition = "text")
    String summary;

    // ---------- Quan hệ ngược (One-to-Many) ----------

    @Builder.Default
    @OneToMany(mappedBy = "profile")
    @OrderBy("assignedAt DESC")
    List<ProfileAssignment> assignments = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "profile")
    @OrderBy("version DESC")
    List<SupportPlan> plans = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "profile")
    List<Appointment> appointments = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "profile")
    @OrderBy("sessionTime DESC")
    List<CounselingSession> sessions = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "profile")
    List<SupportRequest> supportRequests = new ArrayList<>();
}
