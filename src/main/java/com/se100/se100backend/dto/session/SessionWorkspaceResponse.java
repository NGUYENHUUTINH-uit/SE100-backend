package com.se100.se100backend.dto.session;

import com.se100.se100backend.dto.appointment.CounselorAppointmentResponse;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class SessionWorkspaceResponse {

    CounselorAppointmentResponse appointment;
    CounselingSessionDetailResponse session;
    CounselorAppointmentResponse followUpAppointment;
    boolean canEdit;
    String latestPlan;
}
