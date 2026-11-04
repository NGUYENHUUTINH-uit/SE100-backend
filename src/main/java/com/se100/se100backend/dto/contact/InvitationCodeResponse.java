package com.se100.se100backend.dto.contact;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * Mã OTP chỉ xuất hiện trong response này (DB chỉ lưu hash). Sinh viên chuyển mã cho người liên hệ.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class InvitationCodeResponse {

    ContactInvitationResponse invitation;
    String code;
    LocalDateTime codeExpiresAt;
}
