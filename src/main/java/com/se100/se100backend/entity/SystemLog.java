package com.se100.se100backend.entity;

import com.se100.se100backend.enums.LogResult;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.ColumnTransformer;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.Immutable;

/**
 * Nhật ký hệ thống. NFR-03: lượt truy cập sai quyền cũng phải ghi (DENIED).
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
        name = "\"System_Logs\"",
        indexes = {
                @Index(name = "idx_system_logs_user_created", columnList = "\"UserID\", \"CreatedAt\""),
                @Index(name = "idx_system_logs_target", columnList = "\"TargetEntity\", \"TargetEntityID\"")
        }
)
public class SystemLog extends CreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"LogID\"")
    Integer logId;

    /** Null khi chưa đăng nhập */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"UserID\"")
    User user;

    @NotBlank
    @Size(max = 100)
    @Column(name = "\"Action\"", nullable = false, length = 100)
    String action;

    @Size(max = 100)
    @Column(name = "\"TargetEntity\"", length = 100)
    String targetEntity;

    /** Khóa đa hình: không đặt FK vì có thể trỏ tới nhiều bảng */
    @Column(name = "\"TargetEntityID\"")
    Integer targetEntityId;

    @Builder.Default
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"Result\"", nullable = false)
    LogResult result = LogResult.SUCCESS;

    /** Cột kiểu inet trong DB: ép kiểu khi ghi vì JDBC gửi chuỗi dạng varchar */
    @Size(max = 45)
    @ColumnTransformer(write = "?::inet")
    @Column(name = "\"IPAddress\"", length = 45)
    String ipAddress;

    /** Chi tiết thao tác, ví dụ lý do khóa / xóa tài khoản (V3__system_logs_note.sql) */
    @Column(name = "\"Note\"", columnDefinition = "text")
    String note;
}
