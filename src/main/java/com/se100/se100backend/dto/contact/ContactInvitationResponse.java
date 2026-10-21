package com.se100.se100backend.dto.contact;

import com.se100.se100backend.enums.InvitationStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * Người liên hệ / lời mời hiển thị cho sinh viên.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ContactInvitationResponse {

    Integer contactId;
    String fullName;
    String phoneNumber;
    String relationship;
    Integer priority;
    InvitationStatus status;
    LocalDateTime invitedAt;
    /** Hạn chấp nhận lời mời */
    LocalDateTime expiresAt;
    Boolean isVerified;
    Boolean alertPermission;
}
