package com.se100.se100backend.dto.support;

import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.enums.IssueGroup;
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
public class SupportRequestResponse {

    Integer requestId;
    String requestCode;
    RequestSource source;
    IssueGroup issueGroup;
    String description;
    String contactPhone;
    RequestStatus status;
    String statusNote;
    Integer assignedCounselorId;
    String assignedCounselorName;
    String resolutionNote;
    LocalDateTime closedAt;
    Boolean isFalseSos;
    Boolean canRate;
    Integer myRatingStars;
    String myRatingComment;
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
        Counselor assigned = request.getAssignedTo();

        return SupportRequestResponse.builder()
                .requestId(request.getRequestId())
                .requestCode(request.getRequestCode())
                .source(request.getSource())
                .issueGroup(request.getIssueGroup())
                .description(request.getDescription())
                .contactPhone(request.getContactPhone())
                .status(request.getStatus())
                .statusNote(note)
                .assignedCounselorId(assigned != null ? assigned.getCounselorId() : null)
                .assignedCounselorName(assigned != null ? assigned.getFullName() : null)
                .resolutionNote(request.getResolutionNote())
                .closedAt(request.getClosedAt())
                .isFalseSos(Boolean.TRUE.equals(request.getIsFalseSos()))
                .createdAt(request.getCreatedAt())
                .build();
    }

    @Override
    public String toString() {
        return "SupportRequestResponse(requestId=" + requestId + ", requestCode=" + requestCode +
                ", issueGroup=" + issueGroup + ", status=" + status + ", createdAt=" + createdAt + ")";
    }
}

