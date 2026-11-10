package com.se100.se100backend.dto.contact;

import com.se100.se100backend.entity.ConsentHistory;
import com.se100.se100backend.enums.ConsentAction;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * Một lần cấp / thu hồi quyền nhận cảnh báo của người liên hệ (FR-08: lưu thời điểm xác nhận và thu hồi).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ConsentHistoryResponse {

    Integer consentId;
    ConsentAction action;
    LocalDateTime createdAt;

    public static ConsentHistoryResponse from(ConsentHistory history) {
        return ConsentHistoryResponse.builder()
                .consentId(history.getConsentId())
                .action(history.getAction())
                .createdAt(history.getCreatedAt())
                .build();
    }
}
