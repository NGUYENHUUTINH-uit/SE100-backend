package com.se100.se100backend.dto.sos;

import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class SosResponse {

    Integer requestId;
    String requestCode;
    RequestStatus status;
    RequestSource source;
    Double latitude;
    Double longitude;
    LocalDateTime triggeredAt;
    LocalDateTime createdAt;
    String primaryContactName;
    String primaryContactPhone;
    Boolean contactResponded;
    Boolean outOfHours;
    /** Đã có chuyên viên phụ trách; NEED_RECONTACT/OVERDUE vẫn có thể là chưa ai nhận nên app không suy từ status. */
    Boolean acknowledged;
    /** Trạng thái giao cảnh báo tới người liên hệ chính (PENDING/DELIVERED/FAILED/CANCELLED); null nếu chưa gửi. */
    String primaryContactDelivery;

    public static SosResponse from(SupportRequest request, String primaryContactName, String primaryContactPhone) {
        return from(request, primaryContactName, primaryContactPhone, false);
    }

    public static SosResponse from(
            SupportRequest request,
            String primaryContactName,
            String primaryContactPhone,
            boolean contactResponded
    ) {
        return from(request, primaryContactName, primaryContactPhone, contactResponded, null);
    }

    public static SosResponse from(
            SupportRequest request,
            String primaryContactName,
            String primaryContactPhone,
            boolean contactResponded,
            String primaryContactDelivery
    ) {
        return SosResponse.builder()
                .requestId(request.getRequestId())
                .requestCode(request.getRequestCode())
                .status(request.getStatus())
                .source(request.getSource())
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .triggeredAt(request.getTriggeredAt())
                .createdAt(request.getCreatedAt())
                .primaryContactName(primaryContactName)
                .primaryContactPhone(primaryContactPhone)
                .contactResponded(contactResponded)
                .outOfHours(Boolean.TRUE.equals(request.getIsOutOfHours()))
                .acknowledged(request.getAssignedTo() != null)
                .primaryContactDelivery(primaryContactDelivery)
                .build();
    }
}
