package com.se100.se100backend.dto.rating;

import com.se100.se100backend.enums.RatingTargetType;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class RatingItemResponse {
    Integer ratingId;
    Integer studentId;
    String studentName;
    String studentCode;
    String studentAvatarUrl;
    Integer counselorId;
    String counselorName;
    RatingTargetType targetType;
    Integer targetId;
    Integer stars;
    String comment;
    LocalDateTime createdAt;
}
