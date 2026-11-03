package com.se100.se100backend.event;

import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.SupportRequest;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Sự kiện phát ra khi sinh viên kích hoạt SOS thành công.
 * Tách biệt để các module khác (như SE1-72 gửi cảnh báo / FCM) lắng nghe độc lập sau khi commit transaction.
 */
@Getter
@RequiredArgsConstructor
public class SosAlertTriggeredEvent {
    private final SupportRequest request;
    private final Student student;
}
