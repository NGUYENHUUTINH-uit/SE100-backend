package com.se100.se100backend.service;

import java.util.Collection;

/** Đẩy thông báo FCM (web/app) cho nhân sự khi SOS bị leo thang. */
public interface StaffPushService {

    enum Kind {
        SOS_NEW_ASSIGNMENT,
        SOS_SURGE_BACKUP,
        SOS_BACKUP_ESCALATION,
        SOS_OVERDUE_ESCALATION
    }

    /** Chạy nền, lỗi không ảnh hưởng giao dịch gọi nó; token chết bị xóa. */
    void pushSosEscalation(Collection<Integer> userIds, Kind kind, Integer requestId);
}
