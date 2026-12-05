package com.se100.se100backend.repository.projection;

import com.se100.se100backend.enums.AppointmentStatus;

public record AppointmentCounselorStatusCount(
        Integer counselorId,
        String fullName,
        AppointmentStatus status,
        long count
) {
}
