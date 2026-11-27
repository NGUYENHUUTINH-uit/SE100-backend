package com.se100.se100backend.dto.contact;

import com.se100.se100backend.dto.LinkedStudentResponse;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ContactAlertsListResponse {

    List<LinkedStudentResponse> linkedStudents;
    List<ContactAlertSummaryResponse> activeAlerts;
    List<ContactAlertSummaryResponse> pastAlerts;
    int page;
    int size;
    long totalElements;
}
