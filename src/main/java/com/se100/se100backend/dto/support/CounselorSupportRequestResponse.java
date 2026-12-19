package com.se100.se100backend.dto.support;

import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.enums.IssueGroup;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.SeverityLevel;
import com.se100.se100backend.enums.SurveyResultStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CounselorSupportRequestResponse {

    Integer requestId;
    String requestCode;
    RequestSource source;
    RequestStatus status;
    String statusNote;
    IssueGroup issueGroup;
    SeverityLevel severityLevel;
    String description;
    String contactPhone;
    String resolutionNote;
    Integer profileId;
    StudentSummaryDto student;
    CounselorSummaryDto assignedTo;
    LatestSurveySummaryDto latestSurvey;
    LocalDateTime createdAt;
    LocalDateTime acknowledgedAt;
    LocalDateTime updatedAt;
    LocalDateTime closedAt;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class StudentSummaryDto {
        Integer studentId;
        String studentCode;
        String fullName;
        String avatarUrl;
        String faculty;
        String major;
        String phoneNumber;
        Boolean isPhoneVerified;
        String email;

        @Override
        public String toString() {
            return "StudentSummaryDto(studentId=" + studentId + ", studentCode=" + studentCode + ", fullName=" + fullName + ")";
        }
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class CounselorSummaryDto {
        Integer counselorId;
        String fullName;
        String specialization;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class LatestSurveySummaryDto {
        Integer resultId;
        Integer surveyId;
        String surveyTitle;
        String surveyVersion;
        Double score;
        Integer maxScore;
        String bandLabel;
        SurveyResultStatus status;
        LocalDateTime createdAt;
    }

    public static CounselorSupportRequestResponse from(SupportRequest request, LatestSurveySummaryDto latestSurvey) {
        String note = switch (request.getStatus()) {
            case PENDING -> "Chưa có chuyên viên tiếp nhận";
            case ACKNOWLEDGED -> "Chuyên viên đã tiếp nhận yêu cầu";
            case IN_PROGRESS -> "Đang trong quá trình hỗ trợ";
            case NEED_RECONTACT -> "Cần liên hệ lại";
            case OVERDUE -> "Đang chờ điều phối bổ sung";
            case CLOSED -> "Yêu cầu đã hoàn tất";
        };

        Student studentEntity = request.getStudent();
        StudentSummaryDto studentDto = studentEntity != null
                ? StudentSummaryDto.builder()
                        .studentId(studentEntity.getStudentId())
                        .studentCode(studentEntity.getStudentCode())
                        .fullName(studentEntity.getFullName())
                        .faculty(studentEntity.getFaculty())
                        .major(studentEntity.getMajor())
                        .phoneNumber(studentEntity.getPhoneNumber())
                        .isPhoneVerified(studentEntity.getIsPhoneVerified())
                        .email(studentEntity.getEmail())
                        .build()
                : null;

        Counselor counselorEntity = request.getAssignedTo();
        CounselorSummaryDto counselorDto = counselorEntity != null
                ? CounselorSummaryDto.builder()
                        .counselorId(counselorEntity.getCounselorId())
                        .fullName(counselorEntity.getFullName())
                        .specialization(counselorEntity.getSpecialization())
                        .build()
                : null;

        return CounselorSupportRequestResponse.builder()
                .requestId(request.getRequestId())
                .requestCode(request.getRequestCode())
                .source(request.getSource())
                .status(request.getStatus())
                .statusNote(note)
                .issueGroup(request.getIssueGroup())
                .severityLevel(request.getSeverityLevel())
                .description(request.getDescription())
                .contactPhone(request.getContactPhone())
                .resolutionNote(request.getResolutionNote())
                .profileId(request.getProfile() != null ? request.getProfile().getProfileId() : null)
                .student(studentDto)
                .assignedTo(counselorDto)
                .latestSurvey(latestSurvey)
                .createdAt(request.getCreatedAt())
                .acknowledgedAt(request.getAcknowledgedAt())
                .updatedAt(request.getUpdatedAt())
                .closedAt(request.getClosedAt())
                .build();
    }

    @Override
    public String toString() {
        return "CounselorSupportRequestResponse(requestId=" + requestId + ", requestCode=" + requestCode +
                ", status=" + status + ", issueGroup=" + issueGroup + ", createdAt=" + createdAt + ")";
    }
}
