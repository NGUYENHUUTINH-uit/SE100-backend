package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Ca trực SOS: chuyên viên chính + dự phòng (US30).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "\"Duty_Shifts\"",
        indexes = @Index(name = "idx_duty_shifts_time", columnList = "\"StartTime\", \"EndTime\""),
        check = {
                @CheckConstraint(name = "chk_duty_shifts_counselors", constraint = "\"PrimaryCounselorID\" <> \"BackupCounselorID\""),
                @CheckConstraint(name = "chk_duty_shifts_time", constraint = "\"EndTime\" > \"StartTime\"")
        }
)
public class DutyShift extends CreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ShiftID\"")
    Integer shiftId;

    @NotNull
    @Column(name = "\"ShiftDate\"", nullable = false)
    LocalDate shiftDate;

    @NotNull
    @Column(name = "\"StartTime\"", nullable = false)
    LocalDateTime startTime;

    @NotNull
    @Column(name = "\"EndTime\"", nullable = false)
    LocalDateTime endTime;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"PrimaryCounselorID\"", nullable = false)
    Counselor primaryCounselor;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"BackupCounselorID\"", nullable = false)
    Counselor backupCounselor;

    /** Người nhận leo thang (giám sát) */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"EscalationContactID\"")
    User escalationContact;
}
