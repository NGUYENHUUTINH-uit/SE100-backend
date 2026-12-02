package com.se100.se100backend.dto.admin;

import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * Một dòng nhật ký thao tác. Không trả cột Note: một số luồng ghi lý do/ghi chú
 * có thể chứa thông tin cá nhân; trang quản trị chỉ cần ai, làm gì, lên đối tượng nào, kết quả.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class SystemLogResponse {

    Integer logId;
    LocalDateTime createdAt;
    /** null = hệ thống tự thực hiện */
    Integer userId;
    String username;
    UserRole role;
    String action;
    String targetEntity;
    Integer targetEntityId;
    LogResult result;
    String ipAddress;
}
