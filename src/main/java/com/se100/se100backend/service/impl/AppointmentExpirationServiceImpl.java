package com.se100.se100backend.service.impl;


import com.se100.se100backend.config.TimeConfig;import com.se100.se100backend.entity.Appointment;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.repository.AppointmentRepository;
import com.se100.se100backend.service.AppointmentExpirationService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AppointmentExpirationServiceImpl implements AppointmentExpirationService {

    static final String ACTION_AUTO_EXPIRE = "SYSTEM_EXPIRE_APPOINTMENT";

    private final AppointmentRepository appointmentRepository;
    private final SystemLogService systemLogService;

    @Override
    @Scheduled(fixedDelayString = "${app.appointment.expire-check-interval-ms:60000}")
    @Transactional
    public int expireOverdueAppointments() {
        List<Appointment> overdue = appointmentRepository.findOverdueByStatuses(
                LocalDateTime.now(TimeConfig.DEFAULT_ZONE), AppointmentRepository.EXPIRABLE_STATUSES);
        return expireAll(overdue);
    }

    @Override
    @Transactional
    public int expireOverdueForCounselor(Integer counselorId) {
        List<Appointment> overdue = appointmentRepository.findOverdueForCounselorByStatuses(
                counselorId, LocalDateTime.now(TimeConfig.DEFAULT_ZONE), AppointmentRepository.EXPIRABLE_STATUSES);
        return expireAll(overdue);
    }

    @Override
    @Transactional
    public int expireOverdueForStudent(Integer studentId) {
        List<Appointment> overdue = appointmentRepository.findOverdueForStudentByStatuses(
                studentId, LocalDateTime.now(TimeConfig.DEFAULT_ZONE), AppointmentRepository.EXPIRABLE_STATUSES);
        return expireAll(overdue);
    }

    private int expireAll(List<Appointment> overdue) {
        if (overdue.isEmpty()) {
            return 0;
        }
        for (Appointment ap : overdue) {
            AppointmentStatus previousStatus = ap.getStatus();
            ap.setStatus(AppointmentStatus.EXPIRED);
            appointmentRepository.saveAndFlush(ap);
            systemLogService.log(
                    null,
                    ACTION_AUTO_EXPIRE,
                    "Appointments",
                    ap.getAppointmentId(),
                    LogResult.SUCCESS,
                    "Tự động hết hạn xác nhận do quá giờ hẹn (trạng thái cũ: " + previousStatus + ")"
            );
        }
        log.info("Đã tự động chuyển {} lịch hẹn quá giờ sang EXPIRED", overdue.size());
        return overdue.size();
    }
}
