package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * Mã OTP xác minh email trường khi sinh viên đăng ký (US01). Chỉ lưu hash của mã.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "\"Email_Verifications\"", indexes = @Index(name = "idx_email_verifications_user", columnList = "\"UserID\""))
public class EmailVerification extends CreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"VerificationID\"")
    Integer verificationId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"UserID\"", nullable = false, updatable = false)
    User user;

    /** Email đã gửi mã tới */
    @NotBlank
    @Column(name = "\"Email\"", nullable = false, updatable = false)
    String email;

    @NotBlank
    @Column(name = "\"CodeHash\"", nullable = false, updatable = false)
    String codeHash;

    @NotNull
    @Column(name = "\"ExpiresAt\"", nullable = false)
    LocalDateTime expiresAt;

    @Builder.Default
    @Column(name = "\"Attempts\"", nullable = false)
    Integer attempts = 0;

    @Column(name = "\"VerifiedAt\"")
    LocalDateTime verifiedAt;
}
