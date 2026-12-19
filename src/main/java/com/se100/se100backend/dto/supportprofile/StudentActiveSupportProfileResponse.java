package com.se100.se100backend.dto.supportprofile;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Value;

import java.util.List;

@Value
@Builder
public class StudentActiveSupportProfileResponse {
    boolean hasActiveProfile;
    Integer profileId;
    String counselorName;
    String counselorAvatarUrl;
    String assignedDate;
    String status;
    String summary;
    List<CounselorGuidanceDto> guidances;

    @Value
    @Builder
    public static class CounselorGuidanceDto {
        String id;
        String sessionTitle;
        @JsonProperty("isShared")
        boolean isShared;
        String adviceText;
        String nextAppointmentInfo;
    }
}
