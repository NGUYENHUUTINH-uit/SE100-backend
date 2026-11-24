package com.se100.se100backend.service;

import com.se100.se100backend.dto.appointment.AppointmentResponse;
import com.se100.se100backend.dto.appointment.AvailableSlotResponse;
import com.se100.se100backend.dto.appointment.BookAppointmentRequest;
import com.se100.se100backend.entity.User;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Sinh viên xem lịch trống và đặt lịch tham vấn trực tiếp (US14, FR-18, FR-19).
 */
public interface StudentAppointmentService {

    List<AvailableSlotResponse> findAvailableSlots(Integer counselorId, LocalDateTime from, LocalDateTime to);

    /** Lịch mới ở trạng thái PENDING (chờ chuyên viên xác nhận) */
    AppointmentResponse book(User student, BookAppointmentRequest request);

    List<AppointmentResponse> listMyAppointments(User student, Scope scope);

    enum Scope { UPCOMING, PAST }
}
