package com.se100.se100backend.dto.supportprofile;

import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.ProfileStatus;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.SeverityLevel;
import com.se100.se100backend.enums.SurveyResultStatus;
import lombok.Builder;
import lombok.Value;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Value
@Builder
public class CounselorProfileDetailResponse {
    Integer profileId;
    StudentSummaryDto student;
    CounselorSummaryDto assignedCounselor;
    LocalDate receivedDate;
    ProfileStatus status;
    String summary;
    LatestPlanDto latestPlan;
    List<ProfileRequestDto> requests;
    List<ProfileSessionDto> sessions;
    List<ProfileAppointmentDto> appointments;
    List<ProfileSurveyResultDto> surveyResults;
    List<ProfileAssignmentDto> assignments;
    LocalDateTime createdAt;
    LocalDateTime updatedAt;

    @Value
    @Builder
    public static class StudentSummaryDto {
        Integer studentId;
        String studentCode;
        String fullName;
        String faculty;
        String major;
        String email;
        String phoneNumber;
        Boolean isPhoneVerified;
    }

    @Value
    @Builder
    public static class CounselorSummaryDto {
        Integer counselorId;
        String fullName;
        String specialization;
        String internalPhone;
    }

    @Value
    @Builder
    public static class LatestPlanDto {
        Integer planId;
        Integer version;
        String plan;
        LocalDate nextFollowUpDate;
        String referralResult;
        CounselorSummaryDto editor;
        LocalDateTime updatedAt;
    }

    @Value
    @Builder
    public static class ProfileRequestDto {
        Integer requestId;
        String requestCode;
        RequestSource source;
        SeverityLevel severityLevel;
        RequestStatus status;
        String issueGroup;
        String description;
        LocalDateTime createdAt;
    }

    @Value
    @Builder
    public static class ProfileSessionDto {
        Integer sessionId;
        Integer appointmentId;
        LocalDateTime sessionTime;
        CounselorSummaryDto editor;
        String sharedInstructions;
        LocalDateTime nextAppointmentDate;
    }

    @Value
    @Builder
    public static class ProfileAppointmentDto {
        Integer appointmentId;
        LocalDateTime startTime;
        LocalDateTime endTime;
        AppointmentStatus status;
        boolean needsSessionNote;
    }

    @Value
    @Builder
    public static class ProfileSurveyResultDto {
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

    @Value
    @Builder
    public static class ProfileAssignmentDto {
        Integer assignmentId;
        CounselorSummaryDto from;
        CounselorSummaryDto to;
        LocalDateTime assignedAt;
    }
}
