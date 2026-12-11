package com.se100.se100backend.dto.contact;

import jakarta.validation.constraints.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CreateContactInvitationRequest {

    @NotBlank(message = "Họ tên người liên hệ không được để trống")
    @Size(max = 150)
    String fullName;

    @NotBlank(message = "Số điện thoại không được để trống")
    @Size(max = 20)
    String phoneNumber;

    @Size(max = 50)
    String relationship;

    /** 1 = liên hệ chính, 2 = liên hệ phụ (BR-01) */
    @NotNull(message = "Thứ tự ưu tiên không được để trống")
    @Min(value = 1, message = "Thứ tự ưu tiên là 1 hoặc 2")
    @Max(value = 2, message = "Thứ tự ưu tiên là 1 hoặc 2")
    Integer priority;

    /** Bật nhận cảnh báo SOS khi người liên hệ xác minh xong; bỏ trống = không bật (FR-08) */
    Boolean allowSosAlert;
}
