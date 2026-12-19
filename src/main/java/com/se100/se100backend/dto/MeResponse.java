package com.se100.se100backend.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MeResponse {

    Integer userId;
    String username;
    UserRole role;
    UserStatus status;
    String fullName;
    String avatarUrl;

    // Chỉ có với COUNSELOR
    String specialization;
    String internalPhone;

    // Chỉ có với STUDENT
    String studentCode;
    String email;
}
