package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.ArrayList;
import java.util.List;

/**
 * Chuyên viên tham vấn. Dùng chung khóa chính với Users (quan hệ 1-1, @MapsId).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "\"Counselors\"")
public class Counselor extends AuditableEntity {

    @Id
    @Column(name = "\"CounselorID\"")
    Integer counselorId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"CounselorID\"")
    User user;

    @NotBlank
    @Size(max = 150)
    @Column(name = "\"FullName\"", nullable = false, length = 150)
    String fullName;

    @Size(max = 255)
    @Column(name = "\"Specialization\"")
    String specialization;

    @Size(max = 20)
    @Column(name = "\"InternalPhone\"", length = 20)
    String internalPhone;

    // ---------- Quan hệ ngược (One-to-Many) ----------

    @Builder.Default
    @OneToMany(mappedBy = "counselor")
    @OrderBy("startTime ASC")
    List<CounselorAvailability> availabilities = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "assignedCounselor")
    List<SupportProfile> assignedProfiles = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "counselor")
    List<Appointment> appointments = new ArrayList<>();
}
