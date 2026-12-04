package com.se100.se100backend.service;

import com.se100.se100backend.event.AppointmentStatusChangedEvent;

public interface AppointmentNotificationService {

    void notifyStudentOnStatusChangeAsync(AppointmentStatusChangedEvent event);
}
