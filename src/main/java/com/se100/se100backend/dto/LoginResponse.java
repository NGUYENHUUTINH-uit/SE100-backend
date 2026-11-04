package com.se100.se100backend.dto;

import com.se100.se100backend.enums.UserRole;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class LoginResponse {

    String accessToken;
    String tokenType;
    Integer userId;
    String username;
    UserRole role;
    String fullName;
    String studentCode;

    public LoginResponse() {
    }

    public LoginResponse(String accessToken, String tokenType, Integer userId, String username, UserRole role, String fullName, String studentCode) {
        this.accessToken = accessToken;
        this.tokenType = tokenType;
        this.userId = userId;
        this.username = username;
        this.role = role;
        this.fullName = fullName;
        this.studentCode = studentCode;
    }
}
