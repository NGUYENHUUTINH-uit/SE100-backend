package com.se100.se100backend.dto.support;

import com.se100.se100backend.enums.IssueGroup;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CreateSupportRequest {

    @NotNull(message = "Nhóm vấn đề không được để trống")
    IssueGroup issueGroup;

    @NotBlank(message = "Mô tả không được để trống")
    @Size(min = 10, max = 1000, message = "Mô tả phải từ 10 đến 1000 ký tự")
    String description;

    @Pattern(regexp = "^\\+?[0-9]{9,15}$", message = "Số điện thoại liên hệ không hợp lệ")
    String contactPhone;

    @Override
    public String toString() {
        return "CreateSupportRequest(issueGroup=" + issueGroup + ", description=[PROTECTED], contactPhone=[PROTECTED])";
    }
}

