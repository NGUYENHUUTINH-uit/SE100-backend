package com.se100.se100backend.dto;

import com.se100.se100backend.enums.UserRole;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class LoginResponse {

    String accessToken;
    String tokenType;
    /** Thời hạn access token (giây) */
    Long expiresIn;
    String refreshToken;
    Integer userId;
    String username;
    String fullName;
    UserRole role;
}
