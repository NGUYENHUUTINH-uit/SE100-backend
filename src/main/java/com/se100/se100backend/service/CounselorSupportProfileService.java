package com.se100.se100backend.service;

import com.se100.se100backend.dto.supportprofile.CounselorProfileDetailResponse;
import com.se100.se100backend.dto.supportprofile.CounselorProfileListItemResponse;
import com.se100.se100backend.dto.supportprofile.CreateSupportProfileRequest;
import com.se100.se100backend.dto.supportprofile.UpdateSupportProfileStatusRequest;
import com.se100.se100backend.dto.supportprofile.UpdateSupportProfileSummaryRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ProfileStatus;

import java.util.List;

public interface CounselorSupportProfileService {

    List<CounselorProfileListItemResponse> listProfiles(User counselorUser, ProfileStatus status, String keyword);

    CounselorProfileDetailResponse getProfileDetail(User counselorUser, Integer profileId);

    CounselorProfileDetailResponse createProfile(User counselorUser, CreateSupportProfileRequest request);

    CounselorProfileDetailResponse updateSummary(User counselorUser, Integer profileId, UpdateSupportProfileSummaryRequest request);

    CounselorProfileDetailResponse updateStatus(User counselorUser, Integer profileId, UpdateSupportProfileStatusRequest request);
}
