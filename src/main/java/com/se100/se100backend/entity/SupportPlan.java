package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Kế hoạch hỗ trợ theo phiên bản (FR-25, FR-26, FR-50). Mỗi lần cập nhật tạo phiên bản mới.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Immutable
@Table(
        name = "\"Support_Plans\"",
        uniqueConstraints = @UniqueConstraint(name = "uk_support_plan_version", columnNames = {"\"ProfileID\"", "\"Version\""})
)
public class SupportPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"PlanID\"")
    Integer planId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ProfileID\"", nullable = false)
    SupportProfile profile;

    @NotNull
    @Positive
    @Column(name = "\"Version\"", nullable = false)
    Integer version;

    @Column(name = "\"Plan\"", columnDefinition = "text")
    String plan;

    @Column(name = "\"NextFollowUpDate\"")
    LocalDate nextFollowUpDate;

    /** Kết quả chuyển chuyên môn thực hiện ngoài hệ thống */
    @Column(name = "\"ReferralResult\"", columnDefinition = "text")
    String referralResult;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"UpdatedBy\"", nullable = false)
    Counselor updatedBy;

    @UpdateTimestamp
    @Column(name = "\"UpdatedAt\"", nullable = false)
    LocalDateTime updatedAt;
}
