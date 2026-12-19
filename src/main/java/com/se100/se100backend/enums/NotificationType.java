package com.se100.se100backend.enums;

public enum NotificationType {
    SOS_INTERNAL,        // FCM nội bộ cho người trực
    BACKUP_ESCALATION,   // Leo thang chuyên viên dự phòng sau 3 phút
    OVERDUE_ESCALATION,  // Leo thang quá hạn sau 8 phút
    CONTACT_ALERT,       // Cảnh báo tới người liên hệ
    APPOINTMENT,
    RECONTACT_REMINDER,
    SUPPORT_REQUEST
}
