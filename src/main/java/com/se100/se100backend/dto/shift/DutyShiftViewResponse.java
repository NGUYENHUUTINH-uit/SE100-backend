package com.se100.se100backend.dto.shift;

import com.se100.se100backend.enums.UserRole;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class DutyShiftViewResponse {

    Integer shiftId;
    LocalDate shiftDate;
    LocalDateTime startTime;
    LocalDateTime endTime;
    Integer primaryCounselorId;
    Integer backupCounselorId;
    Integer escalationContactId;
    boolean primaryInactive;
    boolean backupInactive;
    LocalDateTime createdAt;

    CounselorRef primary;
    CounselorRef backup;
    EscalationContactRef escalationContact;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class CounselorRef {
        Integer counselorId;
        String fullName;
        String internalPhone;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class EscalationContactRef {
        Integer userId;
        String username;
        UserRole role;
    }
}
