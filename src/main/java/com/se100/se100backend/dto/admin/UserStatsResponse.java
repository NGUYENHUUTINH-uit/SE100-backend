package com.se100.se100backend.dto.admin;

import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Map;

/**
 * Số tài khoản (chưa xóa mềm) theo loại tài khoản × trạng thái. Ô không có tài khoản trả 0.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UserStatsResponse {

    long total;
    Map<UserRole, Long> totalByRole;
    Map<UserStatus, Long> totalByStatus;
    Map<UserRole, Map<UserStatus, Long>> byRoleAndStatus;
}
