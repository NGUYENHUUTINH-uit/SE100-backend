package com.se100.se100backend.event;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class ContactAlertRespondedEvent {
    private final Integer alertId;
    private final Integer requestId;
    private final Integer studentUserId;
}
