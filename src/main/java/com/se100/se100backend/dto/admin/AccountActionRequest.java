package com.se100.se100backend.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Lý do bắt buộc cho thao tác nhạy cảm (đặt lại mật khẩu, xóa tài khoản), được lưu vào System_Logs.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AccountActionRequest {

    @NotBlank(message = "Vui lòng nhập lý do")
    @Size(max = 500, message = "Lý do tối đa 500 ký tự")
    String reason;
}
