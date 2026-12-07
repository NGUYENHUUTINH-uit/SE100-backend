package com.se100.se100backend.dto.config;

import com.se100.se100backend.enums.NotifyMethod;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AdminConfigResponse {

    SystemConfigDto config;
    List<ServiceHourDto> serviceHours;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class SystemConfigDto {
        Integer configId;
        String unitName;
        String emergencyPhone;
        NotifyMethod notiMethod;
        Integer sessionDurationMinutes;
        Integer backupEscalationMinutes;
        Integer overdueMinutes;
        Integer contactResponseDeadlineMinutes;
        Integer minAggregationThreshold;
        LocalDateTime updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class ServiceHourDto {
        Integer serviceHourId;
        Integer dayOfWeek;
        LocalTime openTime;
        LocalTime closeTime;
    }
}
