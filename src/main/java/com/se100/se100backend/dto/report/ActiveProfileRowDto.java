package com.se100.se100backend.dto.report;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Một hồ sơ đang hỗ trợ của chuyên viên (SE1-48, FR-50).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ActiveProfileRowDto {
    Integer profileId;
    String studentCode;
    String studentName;
    LocalDate receivedDate;
    String assignedCounselor;
    /** Phiên tham vấn gần nhất (null nếu chưa có phiên nào) */
    LocalDateTime lastSupportAt;
    /** Ngày theo dõi tiếp theo trong kế hoạch mới nhất (UC-TV03) */
    LocalDate nextFollowUpDate;
    boolean followUpOverdue;
}
