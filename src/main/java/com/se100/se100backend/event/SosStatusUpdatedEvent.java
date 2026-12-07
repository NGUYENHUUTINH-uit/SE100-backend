package com.se100.se100backend.event;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Sự kiện đồng bộ trạng thái SOS xuống Người liên hệ an toàn sau khi giao dịch commit.
 */
@Getter
@RequiredArgsConstructor
public class SosStatusUpdatedEvent {
    private final Integer requestId;
    private final String updateKind;
    private final String title;
    private final String body;
}
