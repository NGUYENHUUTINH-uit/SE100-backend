package com.se100.se100backend.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.se100.se100backend.enums.ConsentScope;
import com.se100.se100backend.enums.UserRole;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;

@Data
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LoginResponse {

    String accessToken;
    String tokenType;
    /** Thời hạn access token (giây) */
    Long expiresIn;
    String refreshToken;
    Integer userId;
    String username;
    String fullName;
    String studentCode;
    UserRole role;
    String avatarUrl;

    // ---------- Chỉ có với STUDENT ----------

    Boolean emailVerified;
    /** Các phạm vi dữ liệu sinh viên chưa đồng ý (FR-03). Rỗng = đã đủ */
    List<ConsentScope> missingConsents;

    // ---------- Chỉ có với CONTACT ----------

    List<LinkedStudentResponse> linkedStudents;

    public LoginResponse() {
    }

    public LoginResponse(String accessToken, String tokenType, Long expiresIn, String refreshToken,
                         Integer userId, String username, String fullName, String studentCode,
                         UserRole role, String avatarUrl, Boolean emailVerified, List<ConsentScope> missingConsents,
                         List<LinkedStudentResponse> linkedStudents) {
        this.accessToken = accessToken;
        this.tokenType = tokenType;
        this.expiresIn = expiresIn;
        this.refreshToken = refreshToken;
        this.userId = userId;
        this.username = username;
        this.fullName = fullName;
        this.studentCode = studentCode;
        this.role = role;
        this.avatarUrl = avatarUrl;
        this.emailVerified = emailVerified;
        this.missingConsents = missingConsents;
        this.linkedStudents = linkedStudents;
    }

    public LoginResponse(String accessToken, String tokenType, Long expiresIn, String refreshToken,
                         Integer userId, String username, String fullName, String studentCode,
                         UserRole role, Boolean emailVerified, List<ConsentScope> missingConsents,
                         List<LinkedStudentResponse> linkedStudents) {
        this(accessToken, tokenType, expiresIn, refreshToken, userId, username, fullName, studentCode,
                role, null, emailVerified, missingConsents, linkedStudents);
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
