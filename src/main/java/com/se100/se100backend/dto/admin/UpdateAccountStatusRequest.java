package com.se100.se100backend.dto.admin;

import com.se100.se100backend.enums.UserStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UpdateAccountStatusRequest {

    @NotNull(message = "Trạng thái mới không được để trống")
    UserStatus status;

    @NotBlank(message = "Vui lòng nhập lý do")
    @Size(max = 500, message = "Lý do tối đa 500 ký tự")
    String reason;
}
