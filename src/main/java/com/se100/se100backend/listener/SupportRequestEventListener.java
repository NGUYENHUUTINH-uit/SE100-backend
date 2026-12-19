package com.se100.se100backend.listener;

import com.se100.se100backend.event.SupportRequestUpdatedEvent;
import com.se100.se100backend.service.SupportRequestNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class SupportRequestEventListener {

    private final SupportRequestNotificationService supportRequestNotificationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleSupportRequestUpdated(SupportRequestUpdatedEvent event) {
        log.info("Support request updated requestId={}, action={}. Dispatching student notification async.",
                event.getRequestId(), event.getAction());
        supportRequestNotificationService.notifyStudentOnUpdateAsync(event);
    }
}
