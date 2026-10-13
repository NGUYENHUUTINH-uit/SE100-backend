package com.se100.se100backend.entity;

import com.se100.se100backend.enums.CallResult;
import com.se100.se100backend.enums.CallTarget;
import jakarta.persistence.*;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;

/**
 * Nhật ký từng cuộc gọi tới sinh viên / người liên hệ (US21, US26, FR-38, FR-54). Không xóa.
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
        name = "\"Call_Logs\"",
        check = @CheckConstraint(
                name = "chk_call_logs_contact",
                constraint = "\"TargetType\" <> 'CONTACT' OR \"ContactID\" IS NOT NULL"
        )
)
public class CallLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"CallID\"")
    Integer callId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"RequestID\"", nullable = false)
    SupportRequest request;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"TargetType\"", nullable = false)
    CallTarget targetType;

    /** Bắt buộc khi TargetType = CONTACT */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"ContactID\"")
    EmergencyContact contact;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"CalledBy\"", nullable = false)
    Counselor calledBy;

    @NotNull
    @PastOrPresent
    @Column(name = "\"CalledAt\"", nullable = false)
    LocalDateTime calledAt;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"Result\"", nullable = false)
    CallResult result;

    @Column(name = "\"Note\"", columnDefinition = "text")
    String note;

    @AssertTrue(message = "Phải chọn người liên hệ khi gọi tới CONTACT")
    private boolean isContactValid() {
        return targetType != CallTarget.CONTACT || contact != null;
    }
}
