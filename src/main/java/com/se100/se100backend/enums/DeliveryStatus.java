package com.se100.se100backend.enums;

public enum DeliveryStatus {
    PENDING,
    DELIVERED,
    FAILED,
    CANCELLED,   // Hủy khi sinh viên thu hồi quyền (FR-09, US07)
    BLOCKED      // Bị chặn do không còn quyền chia sẻ (US22)
}
