package com.se100.se100backend.service.impl;


import com.se100.se100backend.config.TimeConfig;import com.se100.se100backend.dto.availability.AvailabilitySlotResponse;
import com.se100.se100backend.dto.availability.CreateAvailabilityRequest;
import com.se100.se100backend.dto.availability.ScheduleConfigResponse;
import com.se100.se100backend.entity.CounselorAvailability;
import com.se100.se100backend.entity.SystemConfig;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.CounselorAvailabilityRepository;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.ServiceHourRepository;
import com.se100.se100backend.repository.SystemConfigRepository;
import com.se100.se100backend.service.CounselorAvailabilityService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class CounselorAvailabilityServiceImpl implements CounselorAvailabilityService {

    static final String ACTION_CREATE = "COUNSELOR_CREATE_AVAILABILITY";
    static final String ACTION_DELETE = "COUNSELOR_DELETE_AVAILABILITY";
    private static final int DEFAULT_SESSION_MINUTES = 50;
    private static final Duration DEFAULT_RANGE = Duration.ofDays(14);
    private static final Duration MAX_RANGE = Duration.ofDays(62);

    private final CounselorAvailabilityRepository availabilityRepository;
    private final CounselorRepository counselorRepository;
    private final SystemConfigRepository systemConfigRepository;
    private final ServiceHourRepository serviceHourRepository;
    private final SystemLogService systemLogService;

    @Override
    @Transactional
    public List<AvailabilitySlotResponse> createSlots(User counselor, CreateAvailabilityRequest request) {
        LocalDateTime start = request.getStartTime().withSecond(0).withNano(0);
        LocalDateTime end = request.getEndTime().withSecond(0).withNano(0);
        if (!end.isAfter(start) || !start.toLocalDate().equals(end.toLocalDate())) {
            throw new AppException(ErrorCode.APPOINTMENT_TIME_INVALID, "Khung giờ phải nằm trong cùng một ngày và kết thúc sau khi bắt đầu");
        }
        if (!start.isAfter(LocalDateTime.now(TimeConfig.DEFAULT_ZONE))) {
            throw new AppException(ErrorCode.APPOINTMENT_TIME_INVALID, "Không tạo được lịch làm việc trong quá khứ");
        }
        int minutes = sessionMinutes();
        List<LocalDateTime> starts = new ArrayList<>();
        for (LocalDateTime t = start; !t.plusMinutes(minutes).isAfter(end); t = t.plusMinutes(minutes)) {
            starts.add(t);
        }
        if (starts.isEmpty()) {
            throw new AppException(ErrorCode.APPOINTMENT_TIME_INVALID, "Khung giờ ngắn hơn một buổi tham vấn (" + minutes + " phút)");
        }
        Integer counselorId = counselor.getUserId();
        if (availabilityRepository.existsOverlap(counselorId, start, starts.getLast().plusMinutes(minutes))) {
            throw new AppException(ErrorCode.AVAILABILITY_OVERLAP);
        }

        String location = StringUtils.hasText(request.getLocation()) ? request.getLocation().trim() : null;
        List<CounselorAvailability> slots;
        try {
            slots = availabilityRepository.saveAllAndFlush(starts.stream().map(t -> CounselorAvailability.builder()
                    .counselor(counselorRepository.getReferenceById(counselorId))
                    .startTime(t)
                    .endTime(t.plusMinutes(minutes))
                    .location(location)
                    .build()).toList());
        } catch (DataIntegrityViolationException ex) {
            // Hai request tạo lịch chồng nhau cùng lúc: ràng buộc ex_avail_no_overlap của DB chặn lại
            throw new AppException(ErrorCode.AVAILABILITY_OVERLAP);
        }
        systemLogService.log(counselor, ACTION_CREATE, "Counselor_Availability", slots.getFirst().getAvailabilityId(),
                LogResult.SUCCESS, slots.size() + " suất từ " + start + " đến " + slots.getLast().getEndTime());
        return slots.stream().map(slot -> toResponse(slot, false)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvailabilitySlotResponse> listSlots(User counselor, LocalDateTime from, LocalDateTime to) {
        LocalDateTime rangeFrom = from != null ? from : LocalDateTime.now(TimeConfig.DEFAULT_ZONE);
        LocalDateTime rangeTo = to != null ? to : rangeFrom.plus(DEFAULT_RANGE);
        if (!rangeTo.isAfter(rangeFrom) || Duration.between(rangeFrom, rangeTo).compareTo(MAX_RANGE) > 0) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Khoảng thời gian không hợp lệ (tối đa 62 ngày)");
        }
        List<CounselorAvailability> slots = availabilityRepository.findActiveInRange(counselor.getUserId(), rangeFrom, rangeTo);
        Set<Integer> booked = slots.isEmpty() ? Set.of()
                : new HashSet<>(availabilityRepository.findBookedIds(slots.stream().map(CounselorAvailability::getAvailabilityId).toList()));
        return slots.stream().map(slot -> toResponse(slot, booked.contains(slot.getAvailabilityId()))).toList();
    }

    @Override
    @Transactional
    public void deleteSlot(User counselor, Integer availabilityId) {
        CounselorAvailability slot = availabilityRepository.findById(availabilityId)
                .filter(found -> found.getDeletedAt() == null)
                .filter(found -> Objects.equals(found.getCounselor().getCounselorId(), counselor.getUserId()))
                .orElseThrow(() -> new AppException(ErrorCode.AVAILABILITY_NOT_FOUND));
        // Trigger fn_availability_locked cũng chặn, kiểm tra trước để trả lỗi rõ ràng
        if (!availabilityRepository.findBookedIds(List.of(availabilityId)).isEmpty()) {
            throw new AppException(ErrorCode.SLOT_ALREADY_BOOKED, "Suất đã có lịch hẹn, không xóa được");
        }
        slot.setDeletedAt(LocalDateTime.now(TimeConfig.DEFAULT_ZONE));
        systemLogService.log(counselor, ACTION_DELETE, "Counselor_Availability", availabilityId, LogResult.SUCCESS, null);
    }

    @Override
    @Transactional(readOnly = true)
    public ScheduleConfigResponse getScheduleConfig() {
        List<ScheduleConfigResponse.ServiceHourItem> hours = serviceHourRepository.findAllByOrderByDayOfWeekAsc().stream()
                .map(h -> ScheduleConfigResponse.ServiceHourItem.builder()
                        .dayOfWeek(h.getDayOfWeek())
                        .openTime(h.getOpenTime())
                        .closeTime(h.getCloseTime())
                        .build())
                .toList();
        return ScheduleConfigResponse.builder()
                .sessionDurationMinutes(sessionMinutes())
                .serviceHours(hours)
                .build();
    }

    private int sessionMinutes() {
        return systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)
                .map(SystemConfig::getSessionDurationMinutes)
                .filter(m -> m > 0)
                .orElse(DEFAULT_SESSION_MINUTES);
    }

    private static AvailabilitySlotResponse toResponse(CounselorAvailability slot, boolean booked) {
        return AvailabilitySlotResponse.builder()
                .availabilityId(slot.getAvailabilityId())
                .startTime(slot.getStartTime())
                .endTime(slot.getEndTime())
                .location(slot.getLocation())
                .booked(booked)
                .build();
    }
}
