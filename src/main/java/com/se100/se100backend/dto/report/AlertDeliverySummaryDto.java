package com.se100.se100backend.dto.report;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

/**
 * Tổng hợp trạng thái giao cảnh báo FCM và phản hồi của người nhận trong kỳ (FR-49).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AlertDeliverySummaryDto {
    long totalAlerts;
    long delivered;
    long failed;
    long pending;
    long cancelled;
    long blocked;
    /** Người nhận đã bấm "Đã nhận" trên cổng phản hồi */
    long recipientAcknowledged;
    long canHelp;
    long cannotHelp;
}
