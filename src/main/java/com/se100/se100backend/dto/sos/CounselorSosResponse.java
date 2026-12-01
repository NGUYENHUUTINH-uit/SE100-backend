package com.se100.se100backend.dto.sos;

import com.se100.se100backend.enums.RequestStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/** Sự kiện SOS hiển thị trên web chuyên viên (FR-28, FR-29) */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CounselorSosResponse {

    Integer requestId;
    String requestCode;
    RequestStatus status;
    Integer studentId;
    String studentCode;
    String studentName;
    String contactPhone;
    Double latitude;
    Double longitude;
    LocalDateTime triggeredAt;
    LocalDateTime createdAt;
    /** Mốc báo dự phòng nếu chưa ai tiếp nhận (createdAt + BackupEscalationMinutes) */
    LocalDateTime backupDueAt;
    LocalDateTime backupNotifiedAt;
    LocalDateTime acknowledgedAt;
    Integer assignedToId;
    String assignedToName;
    /** Sự kiện do chính chuyên viên đang xem tiếp nhận */
    boolean assignedToMe;
}
