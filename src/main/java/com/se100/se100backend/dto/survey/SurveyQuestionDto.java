package com.se100.se100backend.dto.survey;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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
public class SurveyQuestionDto {
    @NotBlank
    String id;

    @NotNull
    Integer order;

    @NotBlank
    String content;

    @Builder.Default
    Boolean isRequired = true;

    @NotEmpty
    @Valid
    List<SurveyOptionDto> options;
}
