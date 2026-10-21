package com.se100.se100backend.dto.admin;

import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Mật khẩu tạm chỉ xuất hiện trong response này, hệ thống không lưu bản rõ.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class TemporaryPasswordResponse {

    UserDetailResponse account;
    String temporaryPassword;
}
