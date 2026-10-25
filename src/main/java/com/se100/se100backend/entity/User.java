package com.se100.se100backend.entity;

import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Getter
@Setter
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "\"Users\"")
public class User extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"UserID\"")
    Integer userId;

    @Column(name = "\"Username\"", unique = true, nullable = false, length = 100)
    String username;

    @Column(name = "\"PasswordHash\"", nullable = false, length = 255)
    String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"Role\"", nullable = false)
    UserRole role;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "\"Status\"", nullable = false)
    UserStatus status = UserStatus.PENDING;

    /** Tài khoản được phép sử dụng hệ thống: đang ACTIVE và chưa bị xóa mềm */
    public boolean isActive() {
        return status == UserStatus.ACTIVE && !isDeleted();
    }

    public User() {
    }

    public User(Integer userId, String username, String passwordHash, UserRole role, UserStatus status) {
        this.userId = userId;
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
        this.status = status != null ? status : UserStatus.PENDING;
    }
}
