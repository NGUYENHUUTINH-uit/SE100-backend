package com.se100.se100backend.service;

import com.se100.se100backend.dto.session.SaveSessionRequest;
import com.se100.se100backend.dto.session.SessionWorkspaceResponse;
import com.se100.se100backend.entity.User;

/**
 * Chuyên viên xem không gian phiên tham vấn và ghi nhận nội dung theo phiên bản (US16, FR-23, FR-24, FR-25, SE1-33).
 */
public interface CounselingSessionService {

    SessionWorkspaceResponse getWorkspace(User counselorUser, Integer appointmentId);

    SessionWorkspaceResponse saveSession(User counselorUser, Integer appointmentId, SaveSessionRequest request);
}
