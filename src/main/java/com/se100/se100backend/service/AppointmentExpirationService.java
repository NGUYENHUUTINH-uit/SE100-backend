package com.se100.se100backend.service;

/**
 * Tự động chuyển các lịch hẹn chưa được xác nhận đã quá giờ bắt đầu sang trạng thái {@code EXPIRED}.
 */
public interface AppointmentExpirationService {

    /**
     * Quét toàn hệ thống và hết hạn các lịch {@code PENDING}/{@code RESCHEDULE_REQUESTED} đã quá giờ.
     */
    int expireOverdueAppointments();

    /**
     * Hết hạn ngay các lịch quá giờ của chuyên viên trước khi hiển thị danh sách.
     */
    int expireOverdueForCounselor(Integer counselorId);

    /**
     * Hết hạn ngay các lịch quá giờ của sinh viên trước khi hiển thị danh sách.
     */
    int expireOverdueForStudent(Integer studentId);
}
