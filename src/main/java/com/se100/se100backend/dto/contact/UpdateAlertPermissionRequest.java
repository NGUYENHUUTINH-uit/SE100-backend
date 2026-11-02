package com.se100.se100backend.dto.contact;

import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

/**
 * Sinh viên bật / tắt quyền nhận cảnh báo SOS của một người liên hệ (FR-08, UC-LH03).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UpdateAlertPermissionRequest {

    @NotNull(message = "Phải chọn bật hoặc tắt quyền nhận cảnh báo")
    Boolean enabled;
}
