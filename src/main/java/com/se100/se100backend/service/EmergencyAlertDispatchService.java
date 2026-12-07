package com.se100.se100backend.service;

public interface EmergencyAlertDispatchService {

    /**
     * Xử lý tạo EmergencyAlert và gửi FCM bất đồng bộ sau khi sự kiện SOS đã commit.
     * Truyền ID thuần, không truyền JPA entity qua ranh giới async.
     */
    void dispatchForSosAsync(Integer requestId, Integer studentId);

    /**
     * Thông báo tức thì ở T0 cho chuyên viên trực chính (và dự phòng nếu đang quá tải, hoặc nhóm trực trong giờ).
     */
    void notifyStaffOnNewSosAsync(Integer requestId);

    /**
     * Gửi thông báo FCM chung chung tới sinh viên khi người liên hệ phản hồi (CAN_HELP / CANNOT_HELP).
     */
    void notifyStudentOnContactResponseAsync(Integer alertId, Integer requestId, Integer studentUserId);

    /**
     * Thông báo đồng bộ trạng thái tới các Người liên hệ khi chuyên viên tiếp nhận, bàn giao, đánh dấu bấm nhầm hoặc đóng sự kiện.
     */
    void notifyContactsOnSosUpdateAsync(Integer requestId, String updateKind, String title, String body);
}
