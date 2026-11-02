package com.se100.se100backend.dto.support;

import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.enums.IssueGroup;
import com.se100.se100backend.enums.RequestStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class SupportRequestResponse {

    Integer requestId;
    String requestCode;
    IssueGroup issueGroup;
    String description;
    String contactPhone;
    RequestStatus status;
    String statusNote;
    LocalDateTime createdAt;

    public static SupportRequestResponse from(SupportRequest request) {
        String note = switch (request.getStatus()) {
            case PENDING -> "Chưa có chuyên viên tiếp nhận";
            case ACKNOWLEDGED -> "Chuyên viên đã tiếp nhận yêu cầu";
            case IN_PROGRESS -> "Đang trong quá trình hỗ trợ";
            case NEED_RECONTACT -> "Cần liên hệ lại";
            case OVERDUE -> "Đang chờ điều phối bổ sung";
            case CLOSED -> "Yêu cầu đã hoàn tất";
        };

        return SupportRequestResponse.builder()
                .requestId(request.getRequestId())
                .requestCode(request.getRequestCode())
                .issueGroup(request.getIssueGroup())
                .description(request.getDescription())
                .contactPhone(request.getContactPhone())
                .status(request.getStatus())
                .statusNote(note)
                .createdAt(request.getCreatedAt())
                .build();
    }

    @Override
    public String toString() {
        return "SupportRequestResponse(requestId=" + requestId + ", requestCode=" + requestCode +
                ", issueGroup=" + issueGroup + ", status=" + status + ", createdAt=" + createdAt + ")";
    }
}

