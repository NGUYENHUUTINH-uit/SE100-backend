package com.se100.se100backend.dto.rating;

import com.se100.se100backend.enums.RatingTargetType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class SubmitRatingRequest {

    @NotNull(message = "Vui lòng chọn loại mục cần đánh giá")
    RatingTargetType targetType;

    @NotNull(message = "Thiếu mã mục cần đánh giá")
    Integer targetId;

    @NotNull(message = "Vui lòng chọn số sao từ 1 đến 5")
    @Min(value = 1, message = "Số sao tối thiểu là 1")
    @Max(value = 5, message = "Số sao tối đa là 5")
    Integer stars;

    @Size(max = 1000, message = "Nhận xét tối đa 1000 ký tự")
    String comment;
}
