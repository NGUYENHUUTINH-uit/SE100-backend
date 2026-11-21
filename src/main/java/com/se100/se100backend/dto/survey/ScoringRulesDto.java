package com.se100.se100backend.dto.survey;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ScoringRulesDto {
    @NotNull
    Integer maxScore;

    @NotEmpty
    @Valid
    List<ScoreThresholdDto> thresholds;
}
