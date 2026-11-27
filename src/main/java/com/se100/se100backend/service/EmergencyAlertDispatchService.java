package com.se100.se100backend.service;

public interface EmergencyAlertDispatchService {

    /**
     * Xử lý tạo EmergencyAlert và gửi FCM bất đồng bộ sau khi sự kiện SOS đã commit.
     * Truyền ID thuần, không truyền JPA entity qua ranh giới async.
     */
    void dispatchForSosAsync(Integer requestId, Integer studentId);
}
