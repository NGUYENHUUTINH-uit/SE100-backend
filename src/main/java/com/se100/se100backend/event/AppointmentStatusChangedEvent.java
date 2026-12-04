package com.se100.se100backend.event;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.time.LocalDateTime;

@Getter
@RequiredArgsConstructor
public class AppointmentStatusChangedEvent {

    public enum Action {
        CONFIRMED,
        KEPT,
        REJECTED
    }

    private final Integer appointmentId;
    private final Integer studentUserId;
    private final Action action;
    private final LocalDateTime startTime;
}
