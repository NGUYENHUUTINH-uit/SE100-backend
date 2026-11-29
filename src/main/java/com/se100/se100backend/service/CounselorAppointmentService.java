package com.se100.se100backend.service;

import com.se100.se100backend.dto.appointment.CounselorAppointmentResponse;
import com.se100.se100backend.dto.appointment.RejectAppointmentRequest;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.AppointmentStatus;

import java.util.List;

/**
 * Chuyên viên quản lý và xác nhận lịch hẹn tham vấn (FR-18, FR-21, FR-22, US17, SE1-32).
 */
public interface CounselorAppointmentService {

    List<CounselorAppointmentResponse> listMyAppointments(User counselorUser, AppointmentStatus status);

    CounselorAppointmentResponse confirm(User counselorUser, Integer appointmentId);

    /** FR-21: giữ lịch cũ khi sinh viên đề nghị đổi nhưng không đổi được */
    CounselorAppointmentResponse keep(User counselorUser, Integer appointmentId);

    /** Từ chối lịch chờ, hủy để sinh viên đặt lại, hoặc hủy lịch đã xác nhận trước giờ hẹn */
    CounselorAppointmentResponse reject(User counselorUser, Integer appointmentId, RejectAppointmentRequest request);

    /** FR-22, BR-09: đánh dấu sinh viên vắng mặt sau giờ hẹn; không tạo sự kiện SOS */
    CounselorAppointmentResponse markNoShow(User counselorUser, Integer appointmentId);
}
