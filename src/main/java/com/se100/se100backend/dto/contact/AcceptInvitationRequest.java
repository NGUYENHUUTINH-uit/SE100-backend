package com.se100.se100backend.dto.contact;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Người liên hệ đã có tài khoản chấp nhận thêm lời mời (ví dụ phụ huynh có hai con cùng học).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AcceptInvitationRequest {

    @NotBlank(message = "Vui lòng nhập mã trong lời mời")
    @Pattern(regexp = "^\\d{6}$", message = "Mã lời mời gồm 6 chữ số")
    String invitationCode;
}
