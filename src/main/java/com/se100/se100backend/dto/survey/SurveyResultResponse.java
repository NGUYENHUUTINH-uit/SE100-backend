package com.se100.se100backend.dto.survey;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.se100.se100backend.enums.SurveyResultStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SurveyResultResponse {

    Integer resultId;
    Integer surveyId;
    String surveyTitle;
    String surveyVersion;
    Integer studentId;
    String studentName;
    String studentCode;
    Double score;
    Integer maxScore;
    String level;
    String levelDescription;
    String recommendation;
    List<SurveyAnswerItemDto> responses;
    SurveyResultStatus status;
    String disclaimer;
    LocalDateTime createdAt;
}
