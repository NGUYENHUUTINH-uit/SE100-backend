package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * Refresh token dạng opaque. Chỉ lưu SHA-256 của token, chuỗi gốc chỉ trả về client một lần.
 * Mỗi lần /refresh sẽ thu hồi token cũ và ghi ReplacedByTokenID (xoay vòng token).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "\"Refresh_Tokens\"",
        indexes = @Index(name = "idx_refresh_tokens_user", columnList = "\"UserID\"")
)
public class RefreshToken extends CreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"TokenID\"")
    Integer tokenId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"UserID\"", nullable = false, updatable = false)
    User user;

    @NotBlank
    @Column(name = "\"TokenHash\"", unique = true, nullable = false, length = 64, updatable = false)
    String tokenHash;

    @NotNull
    @Column(name = "\"ExpiresAt\"", nullable = false, updatable = false)
    LocalDateTime expiresAt;

    @Column(name = "\"RevokedAt\"")
    LocalDateTime revokedAt;

    @Column(name = "\"ReplacedByTokenID\"")
    Integer replacedByTokenId;

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isExpired(LocalDateTime now) {
        return !now.isBefore(expiresAt);
    }
}
