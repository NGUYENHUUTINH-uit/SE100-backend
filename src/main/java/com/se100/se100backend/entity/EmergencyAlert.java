package com.se100.se100backend.entity;

import com.se100.se100backend.enums.DeliveryStatus;
import com.se100.se100backend.enums.RecipientType;
import com.se100.se100backend.enums.SharingBasis;
import jakarta.persistence.*;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Cảnh báo khẩn cấp gửi tới người liên hệ hoặc đầu mối trường.
 * Chia sẻ ngoại lệ (FR-34) do ADMIN phê duyệt (quyết định số 1).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "\"Emergency_Alerts\"",
        indexes = @Index(name = "idx_emergency_alerts_request_delivery", columnList = "\"RequestID\", \"DeliveryStatus\""),
        check = {
                @CheckConstraint(
                        name = "chk_emergency_alerts_contact",
                        constraint = "\"RecipientType\" <> 'CONTACT' OR \"ContactID\" IS NOT NULL"
                ),
                @CheckConstraint(
                        name = "chk_emergency_alerts_exception",
                        constraint = "\"SharingBasis\" <> 'EXCEPTION' OR (\"AuthorizedBy\" IS NOT NULL AND \"ExceptionReason\" IS NOT NULL)"
                )
        }
)
public class EmergencyAlert extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"AlertID\"")
    Integer alertId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"RequestID\"", nullable = false)
    SupportRequest request;

    @Builder.Default
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"RecipientType\"", nullable = false)
    RecipientType recipientType = RecipientType.CONTACT;

    /** Null khi gửi đầu mối trường */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"ContactID\"")
    EmergencyContact contact;

    /** FR-33: lý do chọn người khác / đầu mối trường */
    @Column(name = "\"AlternateRecipientReason\"", columnDefinition = "text")
    String alternateRecipientReason;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"SharingBasis\"", nullable = false)
    SharingBasis sharingBasis;

    @Builder.Default
    @Column(name = "\"UsedSchoolFallback\"", nullable = false)
    Boolean usedSchoolFallback = false;

    // ---------- Chia sẻ ngoại lệ (FR-34) ----------

    /** FR-34: lý do */
    @Column(name = "\"ExceptionReason\"", columnDefinition = "text")
    String exceptionReason;

    /** FR-34: căn cứ */
    @Column(name = "\"ExceptionBasis\"", columnDefinition = "text")
    String exceptionBasis;

    /** FR-34: phạm vi thông tin chia sẻ */
    @Column(name = "\"ExceptionScope\"", columnDefinition = "text")
    String exceptionScope;

    /** Role = ADMIN (quyết định số 1). Bắt buộc khi SharingBasis = EXCEPTION */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"AuthorizedBy\"")
    User authorizedBy;

    @Column(name = "\"AuthorizedAt\"")
    LocalDateTime authorizedAt;

    // ---------- Gửi & phản hồi ----------

    @Builder.Default
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"DeliveryStatus\"", nullable = false)
    DeliveryStatus deliveryStatus = DeliveryStatus.PENDING;

    @Column(name = "\"SentAt\"")
    LocalDateTime sentAt;

    @Column(name = "\"ExpiresAt\"")
    LocalDateTime expiresAt;

    @Column(name = "\"RecipientAck\"")
    LocalDateTime recipientAck;

    @Column(name = "\"CanHelp\"")
    Boolean canHelp;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"CreatedBy\"", nullable = false, updatable = false)
    User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"DeletedBy\"")
    User deletedBy;

    // ---------- Quan hệ ngược (One-to-Many) ----------

    @Builder.Default
    @OneToMany(mappedBy = "alert")
    List<AlertAccessToken> accessTokens = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "alert")
    List<Notification> notifications = new ArrayList<>();

    @AssertTrue(message = "Phải chọn người liên hệ khi RecipientType = CONTACT")
    private boolean isContactValid() {
        return recipientType != RecipientType.CONTACT || contact != null;
    }

    @AssertTrue(message = "Chia sẻ ngoại lệ phải có người phê duyệt và lý do (FR-34)")
    private boolean isExceptionValid() {
        return sharingBasis != SharingBasis.EXCEPTION
                || (authorizedBy != null && exceptionReason != null && !exceptionReason.isBlank());
    }
}
