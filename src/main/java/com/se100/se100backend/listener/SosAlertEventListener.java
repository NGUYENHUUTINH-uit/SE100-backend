package com.se100.se100backend.listener;

import com.se100.se100backend.event.SosAlertTriggeredEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
public class SosAlertEventListener {

    /**
     * Lắng nghe sự kiện SOS kích hoạt thành công SAU KHI transaction commit (requirement 8).
     * Luồng gửi thông báo khẩn cấp / FCM sẽ được cắm vào đây trong SE1-72 mà không ảnh hưởng tới thời gian phản hồi của API SOS.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleSosAlertTriggered(SosAlertTriggeredEvent event) {
        log.info("SOS event committed successfully: requestId={}, requestCode={}, studentId={}. Ready for notification dispatch (SE1-72).",
                event.getRequest().getRequestId(),
                event.getRequest().getRequestCode(),
                event.getStudent().getStudentId());
    }
}
