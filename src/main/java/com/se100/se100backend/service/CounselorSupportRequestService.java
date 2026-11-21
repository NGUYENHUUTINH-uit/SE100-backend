package com.se100.se100backend.service;

import com.se100.se100backend.dto.support.CounselorSupportRequestResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.IssueGroup;
import com.se100.se100backend.enums.RequestStatus;

import java.util.List;

public interface CounselorSupportRequestService {

    List<CounselorSupportRequestResponse> listSupportRequests(
            User counselorUser,
            RequestStatus status,
            IssueGroup issueGroup,
            String assignedScope,
            String keyword
    );

    CounselorSupportRequestResponse getSupportRequestDetail(User counselorUser, Integer requestId);

    CounselorSupportRequestResponse acknowledgeRequest(User counselorUser, Integer requestId);
}
