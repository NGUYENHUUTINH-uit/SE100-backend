package com.se100.se100backend.dto.report;

import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * Sự kiện khẩn cấp chưa hoàn tất: chưa có người tiếp nhận, quá hạn hoặc cần liên hệ lại (FR-49).
 * Chỉ có mã sự kiện, không có danh tính hay nội dung tâm lý của sinh viên (FR-52).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class OpenEmergencyEventDto {
    Integer requestId;
    String requestCode;
    RequestSource source;
    RequestStatus status;
    LocalDateTime createdAt;
    String assignedCounselor;
    long failedAlerts;
}
