package com.se100.se100backend.repository.projection;

import com.se100.se100backend.enums.IssueGroup;

public record IssueGroupStats(
        IssueGroup issueGroup,
        long requestCount,
        long uniqueStudentCount
) {
}
