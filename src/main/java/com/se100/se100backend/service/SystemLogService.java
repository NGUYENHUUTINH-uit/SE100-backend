package com.se100.se100backend.service;

import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;

public interface SystemLogService {

    /**
     * Ghi nhật ký trong transaction riêng (NFR-03): lượt bị từ chối vẫn được lưu
     * dù request ném exception. Lỗi khi ghi log không làm hỏng nghiệp vụ chính.
     */
    void log(User user, String action, LogResult result);

    /**
     * Ghi thao tác của {@code actor} lên một đối tượng cụ thể, kèm ghi chú (lý do, trạng thái cũ/mới...).
     */
    void log(User actor, String action, String targetEntity, Integer targetEntityId, LogResult result, String note);
}
