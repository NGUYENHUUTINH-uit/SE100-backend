package com.se100.se100backend.entity;

import com.se100.se100backend.enums.AppointmentStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * Lịch hẹn tham vấn.
 * Migration: UNIQUE ("AvailabilityID") WHERE "Status" IN ('PENDING','CONFIRMED') AND "DeletedAt" IS NULL (BR-02).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "\"Appointments\"",
        indexes = {
                @Index(name = "idx_appointments_availability", columnList = "\"AvailabilityID\""),
                @Index(name = "idx_appointments_student_status", columnList = "\"StudentID\", \"Status\"")
        }
)
public class Appointment extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"AppointmentID\"")
    Integer appointmentId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"StudentID\"", nullable = false)
    Student student;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"CounselorID\"", nullable = false)
    Counselor counselor;

    /** Chuyên viên thực hiện thay (US17) */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"SubstituteCounselorID\"")
    Counselor substituteCounselor;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"AvailabilityID\"", nullable = false)
    CounselorAvailability availability;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"ProfileID\"")
    SupportProfile profile;

    /** Sao chép thời gian của suất tại lúc đặt (cột NOT NULL trong DB) để kiểm tra trùng lịch BR-02 */
    @NotNull
    @Column(name = "\"StartTime\"", nullable = false)
    LocalDateTime startTime;

    @NotNull
    @Column(name = "\"EndTime\"", nullable = false)
    LocalDateTime endTime;

    @Builder.Default
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"Status\"", nullable = false)
    AppointmentStatus status = AppointmentStatus.PENDING;

    /** Lý do sinh viên nhập khi đặt lịch (không bắt buộc) */
    @Size(max = 1000)
    @Column(name = "\"Reason\"", columnDefinition = "text")
    String reason;

    /** Chép từ suất trống lúc đặt lịch */
    @Size(max = 255)
    @Column(name = "\"Location\"")
    String location;

    @Column(name = "\"RescheduleNote\"", columnDefinition = "text")
    String rescheduleNote;

    @Column(name = "\"CancelledReason\"", columnDefinition = "text")
    String cancelledReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"ConfirmedBy\"")
    Counselor confirmedBy;

    @Column(name = "\"ConfirmedAt\"")
    LocalDateTime confirmedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"CancelledBy\"")
    User cancelledBy;

    @Column(name = "\"CancelledAt\"")
    LocalDateTime cancelledAt;

    @OneToOne(mappedBy = "appointment", fetch = FetchType.LAZY)
    CounselingSession session;
}
