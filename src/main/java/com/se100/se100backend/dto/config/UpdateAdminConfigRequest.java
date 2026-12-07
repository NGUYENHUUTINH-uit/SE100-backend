package com.se100.se100backend.dto.config;

import com.se100.se100backend.enums.NotifyMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UpdateAdminConfigRequest {

    @Size(max = 255, message = "Tên đơn vị tối đa 255 ký tự")
    String unitName;

    @Pattern(regexp = "^$|^[0-9]{3,15}$|^\\+[0-9]{3,14}$", message = "Số điện thoại gồm 3 đến 15 chữ số (có thể bắt đầu bằng +)")
    String emergencyPhone;

    @NotNull(message = "Vui lòng chọn kênh thông báo")
    NotifyMethod notiMethod;

    @NotNull(message = "Nhập thời lượng buổi tham vấn")
    @Min(value = 15, message = "Thời lượng buổi từ 15 đến 240 phút")
    @Max(value = 240, message = "Thời lượng buổi từ 15 đến 240 phút")
    Integer sessionDurationMinutes;

    @NotNull(message = "Nhập mốc chuyển dự phòng")
    @Min(value = 1, message = "Mốc chuyển dự phòng từ 1 đến 30 phút")
    @Max(value = 30, message = "Mốc chuyển dự phòng từ 1 đến 30 phút")
    Integer backupEscalationMinutes;

    @NotNull(message = "Nhập mốc đánh dấu quá hạn")
    @Min(value = 2, message = "Mốc quá hạn từ 2 đến 60 phút")
    @Max(value = 60, message = "Mốc quá hạn từ 2 đến 60 phút")
    Integer overdueMinutes;

    @NotNull(message = "Nhập thời hạn chờ người liên hệ phản hồi")
    @Min(value = 5, message = "Thời hạn chờ phản hồi từ 5 đến 240 phút")
    @Max(value = 240, message = "Thời hạn chờ phản hồi từ 5 đến 240 phút")
    Integer contactResponseDeadlineMinutes;

    @NotNull(message = "Nhập ngưỡng gộp nhóm nhỏ")
    @Min(value = 2, message = "Ngưỡng gộp nhóm nhỏ từ 2 đến 50 sinh viên")
    @Max(value = 50, message = "Ngưỡng gộp nhóm nhỏ từ 2 đến 50 sinh viên")
    Integer minAggregationThreshold;

    @Valid
    @NotNull(message = "Danh sách giờ phục vụ không được null")
    List<ServiceHourInput> serviceHours;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class ServiceHourInput {
        @NotNull
        @Min(1)
        @Max(7)
        Integer dayOfWeek;

        @NotNull(message = "Thiếu giờ mở cửa")
        LocalTime openTime;

        @NotNull(message = "Thiếu giờ đóng cửa")
        LocalTime closeTime;
    }
}
