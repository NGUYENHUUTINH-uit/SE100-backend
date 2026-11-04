package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * Liên kết trong FCM -> trang yêu cầu xác thực, có thời hạn (NFR-11).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "\"Alert_Access_Tokens\"")
public class AlertAccessToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"AccessTokenID\"")
    Integer accessTokenId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"AlertID\"", nullable = false)
    EmergencyAlert alert;

    @NotBlank
    @Column(name = "\"TokenHash\"", unique = true, nullable = false)
    String tokenHash;

    @NotNull
    @Column(name = "\"ExpiresAt\"", nullable = false)
    LocalDateTime expiresAt;

    @Column(name = "\"UsedAt\"")
    LocalDateTime usedAt;

    public boolean isUsable(LocalDateTime now) {
        return usedAt == null && now.isBefore(expiresAt);
    }
}
