package com.se100.se100backend.dto.survey;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ScoreThresholdDto {
    @NotNull
    Integer minScore;

    @NotNull
    Integer maxScore;

    @NotBlank
    String level;

    @NotBlank
    String description;

    String recommendation;
}
