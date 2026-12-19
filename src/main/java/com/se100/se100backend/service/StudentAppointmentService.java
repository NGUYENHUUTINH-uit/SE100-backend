package com.se100.se100backend.service;

import com.se100.se100backend.dto.appointment.AppointmentResponse;
import com.se100.se100backend.dto.appointment.AvailableSlotResponse;
import com.se100.se100backend.dto.appointment.BookAppointmentRequest;
import com.se100.se100backend.dto.appointment.CancelAppointmentRequest;
import com.se100.se100backend.dto.appointment.RescheduleAppointmentRequest;
import com.se100.se100backend.entity.User;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Sinh viên xem lịch trống và đặt lịch tham vấn trực tiếp (US14, FR-18, FR-19, FR-21, SE1-31).
 */
public interface StudentAppointmentService {

    List<AvailableSlotResponse> findAvailableSlots(Integer counselorId, LocalDateTime from, LocalDateTime to);

    default List<AvailableSlotResponse> findAvailableSlots(User student, Integer counselorId, LocalDateTime from, LocalDateTime to) {
        return findAvailableSlots(counselorId, from, to);
    }

    /** Lịch mới ở trạng thái PENDING (chờ chuyên viên xác nhận) */
    AppointmentResponse book(User student, BookAppointmentRequest request);

    List<AppointmentResponse> listMyAppointments(User student, Scope scope);

    /** Sinh viên hủy lịch hẹn (SE1-31, FR-21) */
    AppointmentResponse cancel(User student, Integer appointmentId, CancelAppointmentRequest request);

    /** Sinh viên đề nghị đổi lịch hẹn (SE1-31, FR-21) */
    AppointmentResponse requestReschedule(User student, Integer appointmentId, RescheduleAppointmentRequest request);

    enum Scope { UPCOMING, PAST }
}
