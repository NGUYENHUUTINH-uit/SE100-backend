package com.se100.se100backend.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Sinh viên mà người liên hệ đang đứng tên. Chỉ trả thông tin tối thiểu để nhận diện (quyền riêng tư).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class LinkedStudentResponse {

    Integer contactId;
    String studentFullName;
    String relationship;
    Integer priority;
    Boolean isVerified;
    Boolean alertPermission;
}
