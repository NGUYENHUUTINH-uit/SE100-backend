package com.se100.se100backend.listener;

import com.se100.se100backend.event.SosAlertTriggeredEvent;
import com.se100.se100backend.service.EmergencyAlertDispatchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class SosAlertEventListener {

    private final EmergencyAlertDispatchService emergencyAlertDispatchService;

    /**
     * Lắng nghe sự kiện SOS kích hoạt thành công SAU KHI transaction commit.
     * Giao cho EmergencyAlertDispatchService chạy @Async với ID thuần để không chặn API SOS.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleSosAlertTriggered(SosAlertTriggeredEvent event) {
        Integer requestId = event.getRequest().getRequestId();
        Integer studentId = event.getStudent().getStudentId();
        log.info("SOS event committed: requestId={}, studentId={}. Dispatching Contact FCM & T0 Staff Push async.",
                requestId, studentId);
        emergencyAlertDispatchService.dispatchForSosAsync(requestId, studentId);
        emergencyAlertDispatchService.notifyStaffOnNewSosAsync(requestId);
    }
}
