package com.se100.se100backend.service;

import com.se100.se100backend.dto.availability.AvailabilitySlotResponse;
import com.se100.se100backend.dto.availability.CreateAvailabilityRequest;
import com.se100.se100backend.dto.availability.ScheduleConfigResponse;
import com.se100.se100backend.entity.User;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Lịch làm việc của chuyên viên (FR-17): khung giờ được chia thành các suất cho sinh viên đặt.
 */
public interface CounselorAvailabilityService {

    List<AvailabilitySlotResponse> createSlots(User counselor, CreateAvailabilityRequest request);

    List<AvailabilitySlotResponse> listSlots(User counselor, LocalDateTime from, LocalDateTime to);

    ScheduleConfigResponse getScheduleConfig();

    /** Xóa mềm suất chưa có lịch hẹn hiệu lực */
    void deleteSlot(User counselor, Integer availabilityId);
}
