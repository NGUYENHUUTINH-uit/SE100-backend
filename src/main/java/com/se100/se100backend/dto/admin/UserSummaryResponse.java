package com.se100.se100backend.dto.admin;

import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UserSummaryResponse {

    Integer userId;
    String username;
    String fullName;
    String avatarUrl;
    UserRole role;
    UserStatus status;
    LocalDateTime createdAt;
    LocalDateTime updatedAt;
    LocalDateTime deletedAt;
}
