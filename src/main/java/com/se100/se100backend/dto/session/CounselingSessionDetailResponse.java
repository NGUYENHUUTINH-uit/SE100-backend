package com.se100.se100backend.dto.session;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CounselingSessionDetailResponse {

    Integer sessionId;
    Integer appointmentId;
    Integer profileId;
    Integer studentId;
    LocalDateTime sessionTime;
    Integer createdBy;
    LocalDateTime createdAt;
    SessionNoteVersionResponse latest;
    List<SessionNoteVersionResponse> versions;
}
