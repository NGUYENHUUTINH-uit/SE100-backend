package com.se100.se100backend.dto;

import com.se100.se100backend.entity.EmergencyContact;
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

    /** Cần nạp sẵn contact.student (JOIN FETCH) */
    public static LinkedStudentResponse from(EmergencyContact contact) {
        return LinkedStudentResponse.builder()
                .contactId(contact.getContactId())
                .studentFullName(contact.getStudent().getFullName())
                .relationship(contact.getRelationship())
                .priority(contact.getPriority())
                .isVerified(contact.getIsVerified())
                .alertPermission(contact.getAlertPermission())
                .build();
    }
}
