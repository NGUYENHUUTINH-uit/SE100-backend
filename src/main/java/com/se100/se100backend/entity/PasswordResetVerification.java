package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * Mã OTP và reset token dùng một lần cho luồng Quên mật khẩu sinh viên qua SMTP.
 * Chỉ lưu hash của mã OTP (BCrypt) và hash của reset token (SHA-256).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "\"Password_Reset_Verifications\"", indexes = @Index(name = "idx_password_reset_verifications_user", columnList = "\"UserID\""))
public class PasswordResetVerification extends CreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ResetID\"")
    Integer resetId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"UserID\"", nullable = false, updatable = false)
    User user;

    /** Email trường đã gửi mã tới */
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

    /** Hash SHA-256 của reset token cấp sau khi xác thực OTP thành công */
    @Column(name = "\"ResetTokenHash\"", length = 64)
    String resetTokenHash;

    @Column(name = "\"ResetTokenExpiresAt\"")
    LocalDateTime resetTokenExpiresAt;

    @Column(name = "\"ConsumedAt\"")
    LocalDateTime consumedAt;
}
