package com.se100.se100backend.dto.sos;

import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class CounselorAlertContextResponse {
    private StudentInfo student;
    private RequestInfo request;
    private Integer profileId;
    private List<ContactOption> contacts;

    @Data
    @Builder
    public static class StudentInfo {
        private Integer studentId;
        private String studentCode;
        private String fullName;
        private String phoneNumber;
        private String faculty;
    }

    @Data
    @Builder
    public static class RequestInfo {
        private Integer requestId;
        private String requestCode;
        private RequestSource source;
        private RequestStatus status;
    }

    @Data
    @Builder
    public static class ContactOption {
        private Integer contactId;
        private Integer priority;
        private String fullName;
        private String relationship;
        private String phoneNumber;
        private boolean verified;
        private boolean alertPermission;
        private boolean eligibleRecipient;
    }
}
