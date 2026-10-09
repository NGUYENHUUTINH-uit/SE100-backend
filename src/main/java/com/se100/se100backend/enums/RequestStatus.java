package com.se100.se100backend.enums;

public enum RequestStatus {
    PENDING,          // Chờ tiếp nhận
    ACKNOWLEDGED,     // Chuyên viên đã bấm "Đã tiếp nhận"
    IN_PROGRESS,      // Đang xử lý
    NEED_RECONTACT,   // Cần liên hệ lại (FCM lỗi hoặc quá hạn phản hồi)
    OVERDUE,          // Quá 8 phút chưa có ai tiếp nhận
    CLOSED            // Đã hoàn tất đóng sự kiện
}
