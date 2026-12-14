package com.se100.se100backend.dto.sos;

import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import com.se100.se100backend.enums.CallResult;
import com.se100.se100backend.enums.CallTarget;
import com.se100.se100backend.enums.DeliveryStatus;
import com.se100.se100backend.enums.RecipientType;
import com.se100.se100backend.enums.SharingBasis;

import java.time.LocalDateTime;
import java.util.List;

/** Sự kiện SOS hiển thị trên web chuyên viên (FR-28, FR-29) */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CounselorSosResponse {

    Integer requestId;
    String requestCode;
    RequestSource source;
    RequestStatus status;
    String description;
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

    /** Mốc leo thang giám sát nếu vẫn chưa ai nhận (createdAt + OverdueMinutes) */
    LocalDateTime overdueDueAt;
    LocalDateTime escalatedToSupervisorAt;
    boolean outOfHours;
    boolean falseSos;
    String falseSosReason;
    String resolutionNote;
    LocalDateTime closedAt;
    boolean hasStudentCallLog;
    Integer shiftId;
    boolean hasMisclickNote;
    int myActiveSosCount;
    AlertSummaryItem alertSummary;

    /** Chỉ có ở màn chi tiết; danh sách để null */
    List<CallLogItem> callLogs;
    List<ActionItem> actions;
    List<AlertItem> alerts;
    List<UpdateItem> updates;

    public record AlertSummaryItem(int total, int delivered, int failed, int blocked, int acknowledged,
                                   int canHelp, int cannotHelp, boolean usedSchoolFallback) {
        public static AlertSummaryItem empty() {
            return new AlertSummaryItem(0, 0, 0, 0, 0, 0, 0, false);
        }
    }

    public record CallLogItem(Integer callId, CallTarget targetType, CallResult result, String note,
                              LocalDateTime calledAt, String calledByName) {}

    public record ActionItem(Integer actionId, String actionType, String note, LocalDateTime performedAt,
                             String performedByName) {}

    public record AlertItem(Integer alertId, RecipientType recipientType, Integer contactId, String recipientLabel,
                            Integer priority, SharingBasis sharingBasis, boolean usedSchoolFallback,
                            DeliveryStatus deliveryStatus, LocalDateTime sentAt, LocalDateTime recipientAck,
                            Boolean canHelp) {}

    public record UpdateItem(Integer updateId, String content, LocalDateTime createdAt) {}
}
