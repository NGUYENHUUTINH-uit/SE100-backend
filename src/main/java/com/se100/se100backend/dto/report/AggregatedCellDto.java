package com.se100.se100backend.dto.report;

import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Ô số liệu theo nhóm vấn đề; các trường đếm có giá trị null khi bị gộp dưới ngưỡng (FR-52).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AggregatedCellDto {
    String code;
    String label;
    Long value;
    Long uniqueStudents;
    boolean suppressed;
}
