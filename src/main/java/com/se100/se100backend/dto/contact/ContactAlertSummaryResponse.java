package com.se100.se100backend.dto.contact;

import com.se100.se100backend.enums.DeliveryStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ContactAlertSummaryResponse {

    Integer alertId;
    String requestCode;
    String studentName;
    LocalDateTime triggeredAt;
    LocalDateTime sentAt;
    DeliveryStatus deliveryStatus;
    boolean isClosed;
    boolean isNoResponse;
    LocalDateTime recipientAck;
    Boolean canHelp;
    String statusText;
}
