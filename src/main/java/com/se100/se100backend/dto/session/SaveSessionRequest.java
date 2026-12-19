package com.se100.se100backend.dto.session;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class SaveSessionRequest {

    /** Thời điểm bắt đầu thực tế (tùy chọn; mặc định lấy theo giờ bắt đầu lịch hẹn) */
    LocalDateTime sessionStart;

    /** Thời điểm kết thúc thực tế (tùy chọn; nếu truyền phải sau giờ bắt đầu) */
    LocalDateTime sessionEnd;

    @NotBlank(message = "Nội dung cần thiết của phiên tham vấn không được để trống")
    @Size(max = 10000, message = "Nội dung tối đa 10000 ký tự")
    String content;

    @Size(max = 10000, message = "Nhận định chuyên môn tối đa 10000 ký tự")
    String assessment;

    @Size(max = 10000, message = "Hướng dẫn chia sẻ tối đa 10000 ký tự")
    String sharedInstructions;

    @Size(max = 2000, message = "Kế hoạch theo dõi tối đa 2000 ký tự")
    String followUpPlan;

    LocalDate nextAppointmentDate;

    /** ID suất trống (Counselor_Availability) để tự động đặt lịch hẹn tiếp theo ở trạng thái CONFIRMED */
    Integer nextAvailabilityId;
}
