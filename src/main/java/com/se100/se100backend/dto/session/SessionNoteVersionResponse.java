package com.se100.se100backend.dto.session;

import com.se100.se100backend.dto.appointment.CounselorAppointmentResponse;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class SessionNoteVersionResponse {

    Integer versionId;
    Integer sessionId;
    Integer version;
    String content;
    String assessment;
    String sharedInstructions;
    LocalDateTime nextAppointmentDate;
    Integer editedBy;
    CounselorAppointmentResponse.CounselorSummaryDto editor;
    LocalDateTime editedAt;
}
