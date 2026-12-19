package com.se100.se100backend.service;

import com.se100.se100backend.dto.rating.CounselorRatingSummaryResponse;
import com.se100.se100backend.dto.rating.RatingItemResponse;
import com.se100.se100backend.dto.rating.SubmitRatingRequest;
import com.se100.se100backend.entity.User;

import java.util.List;

public interface CounselorRatingService {

    RatingItemResponse submitRating(User studentUser, SubmitRatingRequest request);

    List<RatingItemResponse> getMyRatings(User studentUser);

    CounselorRatingSummaryResponse getMyCounselorRatings(User counselorUser);

    CounselorRatingSummaryResponse getCounselorRatingsForAdmin(Integer counselorId);
}
