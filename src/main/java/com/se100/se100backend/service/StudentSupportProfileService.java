package com.se100.se100backend.service;

import com.se100.se100backend.dto.supportprofile.StudentActiveSupportProfileResponse;
import com.se100.se100backend.entity.User;

public interface StudentSupportProfileService {

    StudentActiveSupportProfileResponse getActiveProfile(User studentUser);
}
