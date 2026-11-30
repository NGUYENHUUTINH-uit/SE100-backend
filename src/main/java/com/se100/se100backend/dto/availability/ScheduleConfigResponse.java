package com.se100.se100backend.dto.availability;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ScheduleConfigResponse {

    Integer sessionDurationMinutes;
    List<ServiceHourItem> serviceHours;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class ServiceHourItem {
        Integer dayOfWeek;
        LocalTime openTime;
        LocalTime closeTime;
    }
}
