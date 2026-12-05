package com.se100.se100backend.entity;

import com.se100.se100backend.enums.NotificationStatus;
import com.se100.se100backend.enums.NotificationType;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * Mỗi lượt gửi FCM / nhắc việc, kể cả lỗi (FR-37, FR-46, US26, US31, US36).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "\"Notifications\"",
        indexes = {
                @Index(name = "idx_notifications_status_created", columnList = "\"Status\", \"CreatedAt\""),
                @Index(name = "idx_notifications_request", columnList = "\"RequestID\"")
        }
)
public class Notification extends CreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"NotificationID\"")
    Integer notificationId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"RecipientUserID\"", nullable = false)
    User recipientUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"RequestID\"")
    SupportRequest request;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"AlertID\"")
    EmergencyAlert alert;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"AppointmentID\"")
    Appointment appointment;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"Type\"", nullable = false)
    NotificationType type;

    @Size(max = 200)
    @Column(name = "\"Title\"", length = 200)
    String title;

    @Column(name = "\"Body\"", columnDefinition = "TEXT")
    String body;

    @Builder.Default
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"Status\"", nullable = false)
    NotificationStatus status = NotificationStatus.PENDING;

    @Size(max = 100)
    @Column(name = "\"ErrorCode\"", length = 100)
    String errorCode;

    @Column(name = "\"SentAt\"")
    LocalDateTime sentAt;

    @Column(name = "\"DeliveredAt\"")
    LocalDateTime deliveredAt;

    @Column(name = "\"ReadAt\"")
    LocalDateTime readAt;
}
