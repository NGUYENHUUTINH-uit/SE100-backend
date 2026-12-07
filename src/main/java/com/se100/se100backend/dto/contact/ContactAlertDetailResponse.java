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
public class ContactAlertDetailResponse {

    Integer alertId;
    String requestCode;
    String studentName;
    String counselorInCharge;
    String counselorPhone;
    /** ASSIGNED_COUNSELOR | ON_DUTY_PRIMARY | SCHOOL_HOTLINE | EMERGENCY_FALLBACK */
    String phoneSource;
    boolean counselorAssigned;
    boolean falseSos;
    LocalDateTime triggeredAt;
    LocalDateTime sentAt;
    DeliveryStatus deliveryStatus;
    boolean isClosed;
    boolean isNoResponse;
    LocalDateTime recipientAck;
    Boolean canHelp;
    String statusText;
    Double latitude;
    Double longitude;
}
