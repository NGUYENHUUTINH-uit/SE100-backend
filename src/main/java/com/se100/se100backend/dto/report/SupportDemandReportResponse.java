package com.se100.se100backend.dto.report;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class SupportDemandReportResponse {
    ReportMetaDto meta;
    long uniqueStudents;
    long totalRequests;
    long completedSurveys;
    List<AggregatedCellDto> byIssueGroup;
    int suppressedGroupCount;
    Long suppressedTotalRequests;
}
