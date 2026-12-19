package com.se100.se100backend.service.impl;


import com.se100.se100backend.config.TimeConfig;import com.se100.se100backend.dto.appointment.AppointmentResponse;
import com.se100.se100backend.dto.appointment.AvailableSlotResponse;
import com.se100.se100backend.dto.appointment.BookAppointmentRequest;
import com.se100.se100backend.dto.appointment.CancelAppointmentRequest;
import com.se100.se100backend.dto.appointment.RescheduleAppointmentRequest;
import com.se100.se100backend.entity.Appointment;
import com.se100.se100backend.entity.CounselorAvailability;
import com.se100.se100backend.entity.CounselorRating;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.RatingTargetType;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.AppointmentRepository;
import com.se100.se100backend.repository.CounselorAvailabilityRepository;
import com.se100.se100backend.repository.CounselorRatingRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.SupportProfileRepository;
import com.se100.se100backend.service.AppointmentExpirationService;
import com.se100.se100backend.service.StudentAppointmentService;
import com.se100.se100backend.service.SystemLogService;
import com.se100.se100backend.service.UserAvatarService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StudentAppointmentServiceImpl implements StudentAppointmentService {

    static final String ACTION_BOOK = "STUDENT_BOOK_APPOINTMENT";
    static final String ACTION_CANCEL = "STUDENT_CANCEL_APPOINTMENT";
    static final String ACTION_RESCHEDULE = "STUDENT_RESCHEDULE_APPOINTMENT";
    private static final Duration DEFAULT_RANGE = Duration.ofDays(14);
    private static final Duration MAX_RANGE = Duration.ofDays(31);

    private final CounselorAvailabilityRepository availabilityRepository;
    private final AppointmentRepository appointmentRepository;
    private final StudentRepository studentRepository;
    private final AppointmentExpirationService appointmentExpirationService;
    private final SystemLogService systemLogService;
    private SupportProfileRepository supportProfileRepository;
    private CounselorRatingRepository counselorRatingRepository;
    private UserAvatarService userAvatarService;

    @Autowired(required = false)
    public void setSupportProfileRepository(SupportProfileRepository supportProfileRepository) {
        this.supportProfileRepository = supportProfileRepository;
    }

    @Autowired(required = false)
    public void setCounselorRatingRepository(CounselorRatingRepository counselorRatingRepository) {
        this.counselorRatingRepository = counselorRatingRepository;
    }

    @Autowired(required = false)
    public void setUserAvatarService(UserAvatarService userAvatarService) {
        this.userAvatarService = userAvatarService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvailableSlotResponse> findAvailableSlots(Integer counselorId, LocalDateTime from, LocalDateTime to) {
        return findAvailableSlots(null, counselorId, from, to);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AvailableSlotResponse> findAvailableSlots(User student, Integer counselorId, LocalDateTime from, LocalDateTime to) {
        LocalDateTime now = LocalDateTime.now(TimeConfig.DEFAULT_ZONE);
        LocalDateTime rangeFrom = from != null ? from : now;
        LocalDateTime rangeTo = to != null ? to : rangeFrom.plus(DEFAULT_RANGE);
        if (!rangeTo.isAfter(rangeFrom) || Duration.between(rangeFrom, rangeTo).compareTo(MAX_RANGE) > 0) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Khoảng thời gian không hợp lệ (tối đa 31 ngày)");
        }
        List<CounselorAvailability> slots = availabilityRepository.findOpenForStudents(
                counselorId, now, rangeFrom, rangeTo,
                UserStatus.ACTIVE, AppointmentRepository.ACTIVE_STATUSES);

        Integer assignedCounselorId = (student != null && supportProfileRepository != null)
                ? supportProfileRepository.findFirstActiveByStudentId(student.getUserId())
                        .map(p -> p.getAssignedCounselor().getCounselorId())
                        .orElse(null)
                : null;

        Set<Integer> counselorIds = slots.stream()
                .map(s -> s.getCounselor().getCounselorId())
                .collect(Collectors.toSet());

        Map<Integer, CounselorRatingRepository.CounselorAggregate> aggMap = new HashMap<>();
        if (counselorRatingRepository != null && !counselorIds.isEmpty()) {
            for (CounselorRatingRepository.CounselorAggregate agg : counselorRatingRepository.findAggregatesByCounselorIds(counselorIds)) {
                aggMap.put(agg.getCounselorId(), agg);
            }
        }
        Map<Integer, String> avatars = (userAvatarService != null && !counselorIds.isEmpty())
                ? userAvatarService.resolveAvatarUrls(counselorIds)
                : Map.of();

        return slots.stream()
                .map(slot -> {
                    Integer cId = slot.getCounselor().getCounselorId();
                    CounselorRatingRepository.CounselorAggregate agg = aggMap.get(cId);
                    long ratingCount = (agg != null && agg.getRatingCount() != null) ? agg.getRatingCount() : 0L;
                    Double avgRating = (ratingCount > 0 && agg.getAverageRating() != null)
                            ? Math.round(agg.getAverageRating() * 10.0) / 10.0
                            : null;
                    return AvailableSlotResponse.builder()
                            .availabilityId(slot.getAvailabilityId())
                            .counselorId(cId)
                            .counselorName(slot.getCounselor().getFullName())
                            .counselorAvatarUrl(avatars.get(cId))
                            .specialization(slot.getCounselor().getSpecialization())
                            .assignedToCurrentStudent(assignedCounselorId != null && assignedCounselorId.equals(cId))
                            .averageRating(avgRating)
                            .ratingCount(ratingCount)
                            .startTime(slot.getStartTime())
                            .endTime(slot.getEndTime())
                            .location(slot.getLocation())
                            .build();
                })
                .sorted(Comparator
                        .comparing((AvailableSlotResponse s) -> Boolean.TRUE.equals(s.getAssignedToCurrentStudent())).reversed()
                        .thenComparing(AvailableSlotResponse::getStartTime)
                        .thenComparing(AvailableSlotResponse::getCounselorId))
                .toList();
    }

    @Override
    @Transactional
    public AppointmentResponse book(User student, BookAppointmentRequest request) {
        CounselorAvailability slot = availabilityRepository.findById(request.getAvailabilityId())
                .filter(found -> found.getDeletedAt() == null)
                .filter(found -> found.getCounselor().getUser().isActive())
                .orElseThrow(() -> new AppException(ErrorCode.AVAILABILITY_NOT_FOUND));
        if (!slot.getStartTime().isAfter(LocalDateTime.now(TimeConfig.DEFAULT_ZONE))) {
            throw new AppException(ErrorCode.APPOINTMENT_TIME_INVALID, "Suất này đã qua giờ, vui lòng chọn suất khác");
        }
        // Kiểm tra trước để trả lỗi rõ ràng; DB vẫn là chốt chặn cuối khi hai người đặt cùng lúc
        if (!availabilityRepository.findBookedIds(List.of(slot.getAvailabilityId())).isEmpty()) {
            throw new AppException(ErrorCode.SLOT_ALREADY_BOOKED);
        }
        if (appointmentRepository.existsStudentOverlap(student.getUserId(), slot.getStartTime(), slot.getEndTime(),
                AppointmentRepository.ACTIVE_STATUSES)) {
            throw new AppException(ErrorCode.STUDENT_APPOINTMENT_OVERLAP);
        }

        Appointment appointment;
        try {
            appointment = appointmentRepository.saveAndFlush(Appointment.builder()
                    .student(studentRepository.getReferenceById(student.getUserId()))
                    .counselor(slot.getCounselor())
                    .availability(slot)
                    // Trigger fn_appointment_rules cũng chép giờ từ suất; đặt sẵn vì entity bắt buộc
                    .startTime(slot.getStartTime())
                    .endTime(slot.getEndTime())
                    .location(slot.getLocation())
                    .reason(StringUtils.hasText(request.getReason()) ? request.getReason().trim() : null)
                    .build());
        } catch (DataIntegrityViolationException ex) {
            throw translate(ex);
        }
        systemLogService.log(student, ACTION_BOOK, "Appointments", appointment.getAppointmentId(), LogResult.SUCCESS, null);
        return toResponse(appointment);
    }

    @Override
    @Transactional
    public List<AppointmentResponse> listMyAppointments(User student, Scope scope) {
        appointmentExpirationService.expireOverdueForStudent(student.getUserId());
        LocalDateTime now = LocalDateTime.now(TimeConfig.DEFAULT_ZONE);
        List<Appointment> appointments = scope == Scope.PAST
                ? appointmentRepository.findPast(student.getUserId(), now, AppointmentRepository.ACTIVE_STATUSES_WITH_RESCHEDULE)
                : appointmentRepository.findUpcoming(student.getUserId(), now, AppointmentRepository.ACTIVE_STATUSES_WITH_RESCHEDULE);
        if (appointments.isEmpty()) {
            return List.of();
        }
        Set<Integer> counselorIds = appointments.stream()
                .map(ap -> ap.getCounselor().getCounselorId()).collect(Collectors.toSet());
        Map<Integer, String> avatars = userAvatarService != null
                ? userAvatarService.resolveAvatarUrls(counselorIds)
                : Map.of();
        Map<Integer, CounselorRating> ratings = new HashMap<>();
        if (counselorRatingRepository != null) {
            List<Integer> apIds = appointments.stream().map(Appointment::getAppointmentId).toList();
            for (CounselorRating cr : counselorRatingRepository.findByStudentAndTargets(
                    student.getUserId(), RatingTargetType.APPOINTMENT, apIds)) {
                ratings.put(cr.getTargetId(), cr);
            }
        }
        return appointments.stream().map(ap -> {
            AppointmentResponse dto = toResponse(ap);
            dto.setCounselorAvatarUrl(avatars.get(ap.getCounselor().getCounselorId()));
            CounselorRating rating = ratings.get(ap.getAppointmentId());
            dto.setCanRate(ap.getStatus() == AppointmentStatus.COMPLETED && rating == null);
            if (rating != null) {
                dto.setMyRatingStars(rating.getStars());
                dto.setMyRatingComment(rating.getComment());
            }
            return dto;
        }).toList();
    }

    @Override
    @Transactional
    public AppointmentResponse cancel(User student, Integer appointmentId, CancelAppointmentRequest request) {
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .filter(a -> a.getDeletedAt() == null)
                .orElseThrow(() -> new AppException(ErrorCode.APPOINTMENT_NOT_FOUND));

        if (!appointment.getStudent().getStudentId().equals(student.getUserId())) {
            throw new AppException(ErrorCode.APPOINTMENT_ACCESS_DENIED);
        }

        if (!appointment.getStartTime().isAfter(LocalDateTime.now(TimeConfig.DEFAULT_ZONE))) {
            throw new AppException(ErrorCode.CANNOT_CANCEL_PAST_APPOINTMENT);
        }

        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new AppException(ErrorCode.APPOINTMENT_STATUS_INVALID, "Lịch hẹn này đã bị hủy trước đó");
        }
        if (appointment.getStatus() == AppointmentStatus.COMPLETED) {
            throw new AppException(ErrorCode.APPOINTMENT_STATUS_INVALID, "Không thể hủy lịch hẹn đã hoàn thành");
        }
        if (appointment.getStatus() == AppointmentStatus.NO_SHOW) {
            throw new AppException(ErrorCode.APPOINTMENT_STATUS_INVALID, "Không thể hủy lịch hẹn đã đánh dấu vắng mặt");
        }
        if (appointment.getStatus() == AppointmentStatus.EXPIRED) {
            throw new AppException(ErrorCode.APPOINTMENT_STATUS_INVALID, "Lịch hẹn này đã hết hạn xác nhận");
        }

        appointment.setStatus(AppointmentStatus.CANCELLED);
        appointment.setCancelledReason(request.getReason().trim());
        appointment.setCancelledBy(student);
        appointment.setCancelledAt(LocalDateTime.now(TimeConfig.DEFAULT_ZONE));

        appointmentRepository.save(appointment);
        systemLogService.log(student, ACTION_CANCEL, "Appointments", appointment.getAppointmentId(), LogResult.SUCCESS, request.getReason().trim());
        return toResponse(appointment);
    }

    @Override
    @Transactional
    public AppointmentResponse requestReschedule(User student, Integer appointmentId, RescheduleAppointmentRequest request) {
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .filter(a -> a.getDeletedAt() == null)
                .orElseThrow(() -> new AppException(ErrorCode.APPOINTMENT_NOT_FOUND));

        if (!appointment.getStudent().getStudentId().equals(student.getUserId())) {
            throw new AppException(ErrorCode.APPOINTMENT_ACCESS_DENIED);
        }

        if (!appointment.getStartTime().isAfter(LocalDateTime.now(TimeConfig.DEFAULT_ZONE))) {
            throw new AppException(ErrorCode.CANNOT_CANCEL_PAST_APPOINTMENT, "Không thể đề nghị đổi lịch cho cuộc hẹn đã qua giờ");
        }

        if (appointment.getStatus() != AppointmentStatus.PENDING && appointment.getStatus() != AppointmentStatus.CONFIRMED) {
            throw new AppException(ErrorCode.APPOINTMENT_STATUS_INVALID, "Chỉ có thể đề nghị đổi lịch cho cuộc hẹn đang chờ hoặc đã xác nhận");
        }

        appointment.setStatus(AppointmentStatus.RESCHEDULE_REQUESTED);
        appointment.setRescheduleNote(request.getRescheduleNote().trim());

        appointmentRepository.save(appointment);
        systemLogService.log(student, ACTION_RESCHEDULE, "Appointments", appointment.getAppointmentId(), LogResult.SUCCESS, request.getRescheduleNote().trim());
        return toResponse(appointment);
    }

    /** Lỗi ràng buộc DB khi hai yêu cầu đặt lịch chạy đồng thời -> mã lỗi nghiệp vụ */
    static AppException translate(DataIntegrityViolationException ex) {
        String cause = String.valueOf(ex.getMostSpecificCause().getMessage());
        if (cause.contains("uq_appt_active_slot") || cause.contains("ex_appt_counselor_overlap")) {
            return new AppException(ErrorCode.SLOT_ALREADY_BOOKED);
        }
        if (cause.contains("ex_appt_student_overlap")) {
            return new AppException(ErrorCode.STUDENT_APPOINTMENT_OVERLAP);
        }
        if (cause.contains("đã qua giờ")) {
            return new AppException(ErrorCode.APPOINTMENT_TIME_INVALID, "Suất này đã qua giờ, vui lòng chọn suất khác");
        }
        throw ex;
    }

    private static AppointmentResponse toResponse(Appointment appointment) {
        return AppointmentResponse.builder()
                .appointmentId(appointment.getAppointmentId())
                .status(appointment.getStatus())
                .counselorId(appointment.getCounselor().getCounselorId())
                .counselorName(appointment.getCounselor().getFullName())
                .startTime(appointment.getStartTime())
                .endTime(appointment.getEndTime())
                .location(appointment.getLocation())
                .reason(appointment.getReason())
                .rescheduleNote(appointment.getRescheduleNote())
                .cancelledReason(appointment.getCancelledReason())
                .confirmedAt(appointment.getConfirmedAt())
                .cancelledAt(appointment.getCancelledAt())
                .createdAt(appointment.getCreatedAt())
                .build();
    }
}
