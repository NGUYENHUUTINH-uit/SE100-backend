package com.se100.se100backend.dto.survey;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CreateSurveyRequest {

    @NotBlank(message = "Tên bộ khảo sát không được để trống")
    @Size(max = 255, message = "Tên bộ khảo sát tối đa 255 ký tự")
    String title;

    @Size(max = 255, message = "Nguồn tham khảo tối đa 255 ký tự")
    String source;

    @NotBlank(message = "Phiên bản không được để trống")
    @Size(max = 20, message = "Phiên bản tối đa 20 ký tự")
    String version;

    @NotEmpty(message = "Danh sách câu hỏi không được để trống")
    @Valid
    List<SurveyQuestionDto> questions;

    @NotNull(message = "Quy tắc tính điểm không được để trống")
    @Valid
    ScoringRulesDto scoringRules;
}
