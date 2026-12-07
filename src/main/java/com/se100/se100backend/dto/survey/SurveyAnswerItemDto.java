package com.se100.se100backend.dto.survey;

import jakarta.validation.constraints.NotBlank;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class SurveyAnswerItemDto {
    @NotBlank
    String questionId;

    @NotBlank
    String optionId;

    /** Bỏ qua giá trị client gửi: backend tự tra điểm theo optionId (giữ trường để app cũ không lỗi) */
    Integer score;
}
