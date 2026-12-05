package com.se100.se100backend.listener;

import com.se100.se100backend.event.AppointmentStatusChangedEvent;
import com.se100.se100backend.service.AppointmentNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class AppointmentNotificationListener {

    private final AppointmentNotificationService appointmentNotificationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleAppointmentStatusChanged(AppointmentStatusChangedEvent event) {
        log.info("Appointment status changed appointmentId={}, action={}. Dispatching student notification async.",
                event.getAppointmentId(), event.getAction());
        appointmentNotificationService.notifyStudentOnStatusChangeAsync(event);
    }
}
