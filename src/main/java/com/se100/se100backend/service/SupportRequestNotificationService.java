package com.se100.se100backend.service;

import com.se100.se100backend.event.SupportRequestUpdatedEvent;

public interface SupportRequestNotificationService {
    void notifyStudentOnUpdateAsync(SupportRequestUpdatedEvent event);
}
