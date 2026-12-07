package com.se100.se100backend.dto.shift;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CurrentShiftResponse {

    DutyShiftViewResponse shift;
    DutyShiftViewResponse.CounselorRef primary;
    DutyShiftViewResponse.CounselorRef backup;
    /** PRIMARY | BACKUP | OFF_DUTY */
    String myRole;

    @JsonProperty("isWithinServiceHours")
    boolean withinServiceHours;
}
