package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;

/**
 * Lịch sử phân công / chuyển hồ sơ giữa các chuyên viên.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Immutable
@Table(name = "\"Profile_Assignments\"")
public class ProfileAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"AssignmentID\"")
    Integer assignmentId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ProfileID\"", nullable = false)
    SupportProfile profile;

    /** Null khi phân công lần đầu */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"FromCounselorID\"")
    Counselor fromCounselor;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ToCounselorID\"", nullable = false)
    Counselor toCounselor;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"AssignedBy\"", nullable = false)
    User assignedBy;

    @CreationTimestamp
    @Column(name = "\"AssignedAt\"", nullable = false, updatable = false)
    LocalDateTime assignedAt;
}
