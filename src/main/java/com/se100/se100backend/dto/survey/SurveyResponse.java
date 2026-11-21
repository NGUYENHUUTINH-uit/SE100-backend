package com.se100.se100backend.dto.survey;

import com.fasterxml.jackson.annotation.JsonInclude;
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
public class SurveyResponse {

    Integer surveyId;
    String title;
    String source;
    String version;
    List<SurveyQuestionDto> questions;
    ScoringRulesDto scoringRules;
    Integer createdById;
    String createdByName;
    Boolean isApproved;
    Integer approvedById;
    String approvedByName;
    LocalDateTime approvedAt;
    Boolean isActiveVersion;
    LocalDateTime createdAt;
    LocalDateTime updatedAt;
}
