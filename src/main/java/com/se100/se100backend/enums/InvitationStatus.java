package com.se100.se100backend.enums;

/**
 * Trạng thái lời mời người liên hệ, suy ra từ Emergency_Contacts (không lưu thành cột).
 */
public enum InvitationStatus {
    PENDING,   // Chưa chấp nhận, còn trong hạn
    ACCEPTED,  // Người liên hệ đã nhập đúng mã (UserID đã gán)
    EXPIRED    // Quá hạn mà chưa chấp nhận
}
