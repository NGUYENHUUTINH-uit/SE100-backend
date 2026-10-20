package com.se100.se100backend.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.se100.se100backend.enums.ConsentScope;
import com.se100.se100backend.enums.UserRole;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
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
    UserRole role;

    // ---------- Chỉ có với STUDENT ----------

    Boolean emailVerified;
    /** Các phạm vi dữ liệu sinh viên chưa đồng ý (FR-03). Rỗng = đã đủ */
    List<ConsentScope> missingConsents;

    // ---------- Chỉ có với CONTACT ----------

    List<LinkedStudentResponse> linkedStudents;
}
