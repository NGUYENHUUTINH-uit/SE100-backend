package com.se100.se100backend.entity;

import com.se100.se100backend.enums.NotifyMethod;
import jakarta.persistence.*;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * Cấu hình hệ thống.
 * Khóa bí mật FCM KHÔNG lưu ở đây: dùng biến môi trường / secret manager.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "\"System_Config\"")
public class SystemConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ConfigID\"")
    Integer configId;

    @Size(max = 255)
    @Column(name = "\"UnitName\"")
    String unitName;

    @Size(max = 20)
    @Column(name = "\"EmergencyPhone\"", length = 20)
    String emergencyPhone;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"NotiMethod\"")
    NotifyMethod notiMethod;

    /** FR-17 */
    @Positive
    @Column(name = "\"SessionDurationMinutes\"")
    Integer sessionDurationMinutes;

    /** FR-53 */
    @Builder.Default
    @Positive
    @Column(name = "\"BackupEscalationMinutes\"")
    Integer backupEscalationMinutes = 3;

    /** FR-53 */
    @Builder.Default
    @Positive
    @Column(name = "\"OverdueMinutes\"")
    Integer overdueMinutes = 8;

    /** FR-38 */
    @Positive
    @Column(name = "\"ContactResponseDeadlineMinutes\"")
    Integer contactResponseDeadlineMinutes;

    /** FR-52, US39: nhóm nhỏ hơn ngưỡng bị gộp */
    @Builder.Default
    @Positive
    @Column(name = "\"MinAggregationThreshold\"")
    Integer minAggregationThreshold = 5;

    @Size(max = 255)
    @Column(name = "\"FcmProjectId\"")
    String fcmProjectId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"UpdatedBy\"")
    User updatedBy;

    @UpdateTimestamp
    @Column(name = "\"UpdatedAt\"")
    LocalDateTime updatedAt;
}
