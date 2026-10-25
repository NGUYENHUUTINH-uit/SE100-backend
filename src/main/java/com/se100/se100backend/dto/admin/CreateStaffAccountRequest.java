package com.se100.se100backend.dto.admin;

import com.se100.se100backend.enums.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Tạo tài khoản nhân sự. Mật khẩu do hệ thống sinh và trả về đúng một lần.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CreateStaffAccountRequest {

    @NotBlank(message = "Tên đăng nhập không được để trống")
    @Size(min = 4, max = 100, message = "Tên đăng nhập phải từ 4 đến 100 ký tự")
    @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "Tên đăng nhập chỉ gồm chữ không dấu, số và . _ -")
    String username;

    /** COUNSELOR hoặc ADMIN */
    @NotNull(message = "Vai trò không được để trống")
    UserRole role;

    // ---------- Chỉ dùng cho COUNSELOR (lưu vào bảng Counselors; ADMIN không có bảng hồ sơ) ----------

    /** Bắt buộc với COUNSELOR */
    @Size(max = 150)
    String fullName;

    @Size(max = 255)
    String specialization;

    /** Để trống nếu không có; nếu nhập phải 3-15 chữ số (ràng buộc ck_counselors_phone trong DB) */
    @Pattern(regexp = "^$|^\\+?[0-9]{3,15}$", message = "Số nội bộ gồm 3 đến 15 chữ số")
    String internalPhone;
}
