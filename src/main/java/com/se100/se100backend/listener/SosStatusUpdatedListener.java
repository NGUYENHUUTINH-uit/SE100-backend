package com.se100.se100backend.listener;

import com.se100.se100backend.event.SosStatusUpdatedEvent;
import com.se100.se100backend.service.EmergencyAlertDispatchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class SosStatusUpdatedListener {

    private final EmergencyAlertDispatchService emergencyAlertDispatchService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleSosStatusUpdated(SosStatusUpdatedEvent event) {
        log.info("SOS status updated: requestId={}, kind={}. Syncing Contacts async.",
                event.getRequestId(), event.getUpdateKind());
        emergencyAlertDispatchService.notifyContactsOnSosUpdateAsync(
                event.getRequestId(),
                event.getUpdateKind(),
                event.getTitle(),
                event.getBody()
        );
    }
}
