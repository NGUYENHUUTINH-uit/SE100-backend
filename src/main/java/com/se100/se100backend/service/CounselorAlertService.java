package com.se100.se100backend.service;

import com.se100.se100backend.dto.sos.CounselorAlertContextResponse;
import com.se100.se100backend.dto.sos.CreateCounselorAlertRequest;
import com.se100.se100backend.entity.User;

public interface CounselorAlertService {

    CounselorAlertContextResponse getAlertContext(User counselorUser, Integer studentId, Integer requestId);

    Integer createManualAlert(User counselorUser, CreateCounselorAlertRequest request);
}
