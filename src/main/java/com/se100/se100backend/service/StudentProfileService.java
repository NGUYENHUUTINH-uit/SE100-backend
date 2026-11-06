package com.se100.se100backend.service;

import com.se100.se100backend.dto.profile.StudentProfileResponse;
import com.se100.se100backend.dto.profile.UpdateStudentProfileRequest;
import com.se100.se100backend.entity.User;

public interface StudentProfileService {

    StudentProfileResponse getProfile(User user);

    StudentProfileResponse updateProfile(User user, UpdateStudentProfileRequest request);
}
