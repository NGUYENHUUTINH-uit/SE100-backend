package com.se100.se100backend.dto.sos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class TriggerSosRequest {

    @NotBlank(message = "Idempotency key không được để trống")
    @Size(max = 100, message = "Idempotency key tối đa 100 ký tự")
    @Schema(description = "Khóa idempotent chống gửi lặp sự kiện SOS (UUID do client sinh)", example = "550e8400-e29b-41d4-a716-446655440000")
    String idempotencyKey;

    @DecimalMin(value = "-90.0", message = "Vĩ độ không hợp lệ")
    @DecimalMax(value = "90.0", message = "Vĩ độ không hợp lệ")
    @Schema(description = "Vĩ độ GPS (tùy chọn)", example = "10.8700")
    Double latitude;

    @DecimalMin(value = "-180.0", message = "Kinh độ không hợp lệ")
    @DecimalMax(value = "180.0", message = "Kinh độ không hợp lệ")
    @Schema(description = "Kinh độ GPS (tùy chọn)", example = "106.8030")
    Double longitude;

    @Schema(description = "Thời điểm client bấm SOS (tùy chọn)", example = "2026-11-03T14:30:00")
    LocalDateTime triggeredAt;
}
