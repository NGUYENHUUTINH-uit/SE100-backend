package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * Mã xác minh số điện thoại người liên hệ (US06, FR-06).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "\"Contact_Verifications\"")
public class ContactVerification extends CreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"VerificationID\"")
    Integer verificationId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ContactID\"", nullable = false)
    EmergencyContact contact;

    /** Số đang được xác minh */
    @NotBlank
    @Size(max = 20)
    @Column(name = "\"PhoneNumber\"", nullable = false, length = 20)
    String phoneNumber;

    @NotBlank
    @Column(name = "\"CodeHash\"", nullable = false)
    String codeHash;

    @NotNull
    @Column(name = "\"ExpiresAt\"", nullable = false)
    LocalDateTime expiresAt;

    @Builder.Default
    @PositiveOrZero
    @Column(name = "\"Attempts\"", nullable = false)
    Integer attempts = 0;

    @Column(name = "\"VerifiedAt\"")
    LocalDateTime verifiedAt;
}
