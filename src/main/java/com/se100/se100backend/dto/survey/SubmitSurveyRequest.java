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
public class SubmitSurveyRequest {

    @NotNull(message = "ID bộ khảo sát không được để trống")
    Integer surveyId;

    @NotEmpty(message = "Danh sách câu trả lời không được để trống")
    @Valid
    List<SurveyAnswerItemDto> answers;
}
