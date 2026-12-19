package com.se100.se100backend.dto.rating;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CounselorRatingSummaryResponse {
    Integer counselorId;
    String counselorName;
    Double averageRating;
    long ratingCount;
    Map<Integer, Long> distribution;
    List<RatingItemResponse> items;
}
