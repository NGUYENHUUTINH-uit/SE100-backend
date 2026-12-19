package com.se100.se100backend.event;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class SupportRequestUpdatedEvent {

    public enum Action {
        ACKNOWLEDGED,
        CLOSED,
        SCHEDULED
    }

    private final Integer requestId;
    private final String requestCode;
    private final Integer studentUserId;
    private final Action action;
    private final String counselorName;
    private final String resolutionNote;
}
