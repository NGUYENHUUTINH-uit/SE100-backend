package com.se100.se100backend.listener;

import com.se100.se100backend.event.ContactAlertRespondedEvent;
import com.se100.se100backend.service.EmergencyAlertDispatchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class ContactAlertRespondedListener {

    private final EmergencyAlertDispatchService emergencyAlertDispatchService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleContactAlertResponded(ContactAlertRespondedEvent event) {
        log.info("Contact responded to alertId={}, requestId={}. Notifying student async.",
                event.getAlertId(), event.getRequestId());
        emergencyAlertDispatchService.notifyStudentOnContactResponseAsync(
                event.getAlertId(),
                event.getRequestId(),
                event.getStudentUserId()
        );
    }
}
