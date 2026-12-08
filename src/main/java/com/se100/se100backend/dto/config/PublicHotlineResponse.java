package com.se100.se100backend.dto.config;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PublicHotlineResponse {
    String unitName;
    String emergencyPhone;
    String fallbackEmergencyPhone;
    String serviceHoursDisplay;
}
