package com.se100.se100backend.entity;

import com.se100.se100backend.enums.DevicePlatform;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "\"Device_Tokens\"")
public class DeviceToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"TokenID\"")
    Integer tokenId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"UserID\"", nullable = false)
    User user;

    @NotBlank
    @Column(name = "\"FCMToken\"", unique = true, nullable = false, length = 512)
    String fcmToken;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"Platform\"", nullable = false)
    DevicePlatform platform;

    @UpdateTimestamp
    @Column(name = "\"UpdatedAt\"")
    LocalDateTime updatedAt;
}
