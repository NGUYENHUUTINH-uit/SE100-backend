package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.ArrayList;
import java.util.List;

/**
 * Người liên hệ khẩn cấp: bắt buộc có tài khoản Role = CONTACT (quyết định số 2).
 * Mỗi dòng bắt đầu là một LỜI MỜI do sinh viên tạo (UserID = NULL); khi người liên hệ
 * nhập đúng mã OTP trong lời mời thì UserID được gán và IsVerified = true.
 * Migration V4: UNIQUE (StudentID, Priority) và (StudentID, PhoneNumber) WHERE "DeletedAt" IS NULL (BR-01/FR-05).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "\"Emergency_Contacts\"",
        indexes = {
                @Index(name = "idx_emergency_contacts_student_priority", columnList = "\"StudentID\", \"Priority\""),
                @Index(name = "idx_emergency_contacts_user", columnList = "\"UserID\"")
        },
        check = @CheckConstraint(name = "chk_emergency_contacts_priority", constraint = "\"Priority\" IN (1, 2)")
)
public class EmergencyContact extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ContactID\"")
    Integer contactId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"StudentID\"", nullable = false)
    Student student;

    /** Tài khoản Role = CONTACT; NULL khi lời mời chưa được chấp nhận */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"UserID\"")
    User user;

    @NotNull
    @Min(1)
    @Max(2)
    @Column(name = "\"Priority\"", nullable = false)
    Integer priority;

    @NotBlank
    @Size(max = 150)
    @Column(name = "\"FullName\"", nullable = false, length = 150)
    String fullName;

    @Size(max = 50)
    @Column(name = "\"Relationship\"", length = 50)
    String relationship;

    @NotBlank
    @Pattern(regexp = "^\\+?[0-9]{9,15}$", message = "Số điện thoại không hợp lệ")
    @Column(name = "\"PhoneNumber\"", nullable = false, length = 20)
    String phoneNumber;

    @Builder.Default
    @Column(name = "\"IsVerified\"", nullable = false)
    Boolean isVerified = false;

    /**
     * Lựa chọn SOS của sinh viên. Với lời mời chưa xác minh đây chỉ là lựa chọn lúc mời: mọi chỗ gửi
     * cảnh báo đều kiểm tra thêm IsVerified + UserID nên chưa xác minh thì chưa nhận được (FR-06).
     */
    @Builder.Default
    @Column(name = "\"AlertPermission\"", nullable = false)
    Boolean alertPermission = false;

    // ---------- Quan hệ ngược (One-to-Many) ----------

    @Builder.Default
    @OneToMany(mappedBy = "contact")
    List<ContactVerification> verifications = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "contact")
    @OrderBy("createdAt DESC")
    List<ConsentHistory> consentHistories = new ArrayList<>();

    public boolean isAccepted() {
        return user != null;
    }

    /** Quyền nhận cảnh báo đang có hiệu lực: đã xác minh và sinh viên cho phép */
    public boolean hasEffectiveAlertPermission() {
        return isAccepted() && Boolean.TRUE.equals(isVerified) && Boolean.TRUE.equals(alertPermission);
    }
}
