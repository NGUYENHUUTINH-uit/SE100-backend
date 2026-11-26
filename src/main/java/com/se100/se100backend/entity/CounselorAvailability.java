package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Khung giờ trống của chuyên viên.
 * Không có cột IsBooked: trạng thái đã đặt được tính từ Appointments (PENDING/CONFIRMED).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "\"Counselor_Availability\"",
        uniqueConstraints = @UniqueConstraint(name = "uk_availability_counselor_start", columnNames = {"\"CounselorID\"", "\"StartTime\""}),
        check = @CheckConstraint(name = "chk_availability_time", constraint = "\"EndTime\" > \"StartTime\"")
)
public class CounselorAvailability extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"AvailabilityID\"")
    Integer availabilityId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"CounselorID\"", nullable = false)
    Counselor counselor;

    @NotNull
    @Column(name = "\"StartTime\"", nullable = false)
    LocalDateTime startTime;

    @NotNull
    @Column(name = "\"EndTime\"", nullable = false)
    LocalDateTime endTime;

    /** Địa điểm tham vấn, ví dụ "Phòng A1.204" (glossary GL-22) */
    @Size(max = 255)
    @Column(name = "\"Location\"")
    String location;

    @Builder.Default
    @OneToMany(mappedBy = "availability")
    List<Appointment> appointments = new ArrayList<>();
}
