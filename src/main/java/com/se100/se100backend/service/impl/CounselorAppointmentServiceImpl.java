package com.se100.se100backend.service.impl;


import com.se100.se100backend.config.TimeConfig;import com.se100.se100backend.dto.appointment.CounselorAppointmentResponse;
import com.se100.se100backend.dto.appointment.CounselorAppointmentResponse.CounselorSummaryDto;
import com.se100.se100backend.dto.appointment.CounselorAppointmentResponse.StudentSummaryDto;
import com.se100.se100backend.dto.appointment.RejectAppointmentRequest;
import com.se100.se100backend.entity.Appointment;
import com.se100.se100backend.entity.CounselingSession;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.event.AppointmentStatusChangedEvent;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.AppointmentRepository;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.service.AppointmentExpirationService;
import com.se100.se100backend.service.CounselorAppointmentService;
import com.se100.se100backend.service.SystemLogService;
import com.se100.se100backend.service.UserAvatarService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CounselorAppointmentServiceImpl implements CounselorAppointmentService {

    static final String ACTION_CONFIRM = "COUNSELOR_CONFIRM_APPOINTMENT";
    static final String ACTION_KEEP = "COUNSELOR_KEEP_APPOINTMENT";
    static final String ACTION_REJECT = "COUNSELOR_CANCEL_APPOINTMENT";
    static final String ACTION_NO_SHOW = "COUNSELOR_MARK_NO_SHOW";

    private final AppointmentRepository appointmentRepository;
    private final CounselorRepository counselorRepository;
    private final AppointmentExpirationService appointmentExpirationService;
    private final SystemLogService systemLogService;
    private final ApplicationEventPublisher eventPublisher;
    private UserAvatarService userAvatarService;

    @Autowired(required = false)
    public void setUserAvatarService(UserAvatarService userAvatarService) {
        this.userAvatarService = userAvatarService;
    }

    @Override
    @Transactional
    public List<CounselorAppointmentResponse> listMyAppointments(User counselorUser, AppointmentStatus status) {
        Counselor counselor = requireCounselor(counselorUser);
        appointmentExpirationService.expireOverdueForCounselor(counselor.getCounselorId());
        List<Appointment> appointments = status != null
                ? appointmentRepository.findAllForCounselorByStatus(counselor.getCounselorId(), status)
                : appointmentRepository.findAllForCounselor(counselor.getCounselorId());
        List<CounselorAppointmentResponse> responses = appointments.stream()
                .map(ap -> toResponse(ap, counselor.getCounselorId()))
                .toList();
        attachAvatars(responses);
        return responses;
    }

    private void attachAvatars(List<CounselorAppointmentResponse> responses) {
        if (userAvatarService == null || responses.isEmpty()) {
            return;
        }
        Set<Integer> ids = new HashSet<>();
        for (CounselorAppointmentResponse r : responses) {
            if (r.getStudent() != null && r.getStudent().getStudentId() != null) {
                ids.add(r.getStudent().getStudentId());
            }
            if (r.getCounselor() != null && r.getCounselor().getCounselorId() != null) {
                ids.add(r.getCounselor().getCounselorId());
            }
            if (r.getSubstitute() != null && r.getSubstitute().getCounselorId() != null) {
                ids.add(r.getSubstitute().getCounselorId());
            }
        }
        if (ids.isEmpty()) {
            return;
        }
        Map<Integer, String> avatars = userAvatarService.resolveAvatarUrls(ids);
        for (CounselorAppointmentResponse r : responses) {
            if (r.getStudent() != null) {
                r.getStudent().setAvatarUrl(avatars.get(r.getStudent().getStudentId()));
            }
            if (r.getCounselor() != null) {
                r.getCounselor().setAvatarUrl(avatars.get(r.getCounselor().getCounselorId()));
            }
            if (r.getSubstitute() != null) {
                r.getSubstitute().setAvatarUrl(avatars.get(r.getSubstitute().getCounselorId()));
            }
        }
    }

    @Override
    @Transactional
    public CounselorAppointmentResponse confirm(User counselorUser, Integer appointmentId) {
        Counselor counselor = requireCounselor(counselorUser);
        Appointment appointment = requireOwnedAppointment(counselor.getCounselorId(), appointmentId);

        if (appointment.getStatus() != AppointmentStatus.PENDING) {
            throw new AppException(ErrorCode.APPOINTMENT_STATUS_INVALID,
                    "Chỉ có thể xác nhận lịch hẹn đang ở trạng thái chờ xác nhận");
        }
        if (!appointment.getStartTime().isAfter(LocalDateTime.now(TimeConfig.DEFAULT_ZONE))) {
            throw new AppException(ErrorCode.APPOINTMENT_TIME_INVALID,
                    "Lịch hẹn đã qua giờ, không thể xác nhận");
        }

        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointment.setConfirmedBy(counselor);
        appointment.setConfirmedAt(LocalDateTime.now(TimeConfig.DEFAULT_ZONE));

        Appointment saved = saveWithConstraintTranslation(appointment);
        systemLogService.log(counselorUser, ACTION_CONFIRM, "Appointments", saved.getAppointmentId(), LogResult.SUCCESS, null);
        publishStatusChangedEvent(saved, AppointmentStatusChangedEvent.Action.CONFIRMED);
        return toResponse(saved, counselor.getCounselorId());
    }

    @Override
    @Transactional
    public CounselorAppointmentResponse keep(User counselorUser, Integer appointmentId) {
        Counselor counselor = requireCounselor(counselorUser);
        Appointment appointment = requireOwnedAppointment(counselor.getCounselorId(), appointmentId);

        if (appointment.getStatus() != AppointmentStatus.RESCHEDULE_REQUESTED) {
            throw new AppException(ErrorCode.APPOINTMENT_STATUS_INVALID,
                    "Chỉ có thể giữ lịch cũ khi lịch hẹn đang có đề nghị đổi lịch");
        }
        if (!appointment.getStartTime().isAfter(LocalDateTime.now(TimeConfig.DEFAULT_ZONE))) {
            throw new AppException(ErrorCode.APPOINTMENT_TIME_INVALID,
                    "Lịch hẹn này đã qua giờ, không thể giữ lại");
        }

        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointment.setRescheduleNote(null);
        if (appointment.getConfirmedBy() == null) {
            appointment.setConfirmedBy(counselor);
            appointment.setConfirmedAt(LocalDateTime.now(TimeConfig.DEFAULT_ZONE));
        }

        Appointment saved = saveWithConstraintTranslation(appointment);
        systemLogService.log(counselorUser, ACTION_KEEP, "Appointments", saved.getAppointmentId(), LogResult.SUCCESS, null);
        publishStatusChangedEvent(saved, AppointmentStatusChangedEvent.Action.KEPT);
        return toResponse(saved, counselor.getCounselorId());
    }

    @Override
    @Transactional
    public CounselorAppointmentResponse reject(User counselorUser, Integer appointmentId, RejectAppointmentRequest request) {
        Counselor counselor = requireCounselor(counselorUser);
        Appointment appointment = requireOwnedAppointment(counselor.getCounselorId(), appointmentId);

        AppointmentStatus currentStatus = appointment.getStatus();
        if (currentStatus == AppointmentStatus.CANCELLED
                || currentStatus == AppointmentStatus.COMPLETED
                || currentStatus == AppointmentStatus.NO_SHOW
                || currentStatus == AppointmentStatus.EXPIRED) {
            throw new AppException(ErrorCode.APPOINTMENT_STATUS_INVALID,
                    "Không thể từ chối hoặc hủy lịch hẹn đã ở trạng thái kết thúc");
        }
        if (!appointment.getStartTime().isAfter(LocalDateTime.now(TimeConfig.DEFAULT_ZONE))) {
            throw new AppException(ErrorCode.CANNOT_CANCEL_PAST_APPOINTMENT);
        }

        String trimmedReason = request.getReason().trim();
        appointment.setStatus(AppointmentStatus.CANCELLED);
        appointment.setCancelledReason(trimmedReason);
        appointment.setCancelledBy(counselorUser);
        appointment.setCancelledAt(LocalDateTime.now(TimeConfig.DEFAULT_ZONE));

        Appointment saved = saveWithConstraintTranslation(appointment);
        systemLogService.log(counselorUser, ACTION_REJECT, "Appointments", saved.getAppointmentId(), LogResult.SUCCESS, trimmedReason);
        publishStatusChangedEvent(saved, AppointmentStatusChangedEvent.Action.REJECTED);
        return toResponse(saved, counselor.getCounselorId());
    }

    @Override
    @Transactional
    public CounselorAppointmentResponse markNoShow(User counselorUser, Integer appointmentId) {
        Counselor counselor = requireCounselor(counselorUser);
        Appointment appointment = requireOwnedAppointment(counselor.getCounselorId(), appointmentId);

        if (appointment.getStatus() != AppointmentStatus.CONFIRMED) {
            throw new AppException(ErrorCode.APPOINTMENT_STATUS_INVALID,
                    "Chỉ lịch hẹn đã xác nhận mới có thể đánh dấu vắng mặt");
        }
        if (LocalDateTime.now(TimeConfig.DEFAULT_ZONE).isBefore(appointment.getStartTime())) {
            throw new AppException(ErrorCode.APPOINTMENT_NOT_STARTED_YET);
        }

        // BR-09: đánh dấu vắng mặt không tự động tạo sự kiện SOS
        appointment.setStatus(AppointmentStatus.NO_SHOW);

        Appointment saved = saveWithConstraintTranslation(appointment);
        systemLogService.log(counselorUser, ACTION_NO_SHOW, "Appointments", saved.getAppointmentId(), LogResult.SUCCESS, null);
        return toResponse(saved, counselor.getCounselorId());
    }

    private Counselor requireCounselor(User counselorUser) {
        return requireCounselor(counselorRepository, counselorUser);
    }

    private Appointment requireOwnedAppointment(Integer counselorId, Integer appointmentId) {
        return requireOwnedAppointment(appointmentRepository, counselorId, appointmentId);
    }

    static Counselor requireCounselor(CounselorRepository counselorRepository, User counselorUser) {
        return counselorRepository.findById(counselorUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.COUNSELOR_NOT_FOUND));
    }

    static Appointment requireOwnedAppointment(AppointmentRepository appointmentRepository,
                                             Integer counselorId,
                                             Integer appointmentId) {
        Appointment appointment = appointmentRepository.findByIdWithCounselorDetails(appointmentId)
                .orElseThrow(() -> new AppException(ErrorCode.APPOINTMENT_NOT_FOUND));

        boolean isPrimary = appointment.getCounselor() != null
                && counselorId.equals(appointment.getCounselor().getCounselorId());
        boolean isSubstitute = appointment.getSubstituteCounselor() != null
                && counselorId.equals(appointment.getSubstituteCounselor().getCounselorId());

        if (!isPrimary && !isSubstitute) {
            throw new AppException(ErrorCode.APPOINTMENT_ACCESS_DENIED);
        }
        return appointment;
    }

    private Appointment saveWithConstraintTranslation(Appointment appointment) {
        try {
            return appointmentRepository.saveAndFlush(appointment);
        } catch (DataIntegrityViolationException ex) {
            throw StudentAppointmentServiceImpl.translate(ex);
        }
    }

    private void publishStatusChangedEvent(Appointment appointment, AppointmentStatusChangedEvent.Action action) {
        Student student = appointment.getStudent();
        if (student == null || appointment.getAppointmentId() == null) {
            return;
        }
        Integer studentUserId = student.getUser() != null && student.getUser().getUserId() != null
                ? student.getUser().getUserId()
                : student.getStudentId();
        if (studentUserId == null) {
            return;
        }
        eventPublisher.publishEvent(new AppointmentStatusChangedEvent(
                appointment.getAppointmentId(),
                studentUserId,
                action,
                appointment.getStartTime()
        ));
    }

    static CounselorAppointmentResponse toResponse(Appointment ap, Integer currentCounselorId) {
        Student student = ap.getStudent();
        Counselor counselor = ap.getCounselor();
        Counselor substitute = ap.getSubstituteCounselor();
        CounselingSession session = ap.getSession();
        Integer sessionId = (session != null && session.getDeletedAt() == null) ? session.getSessionId() : null;
        boolean substituteForMe = substitute != null && currentCounselorId.equals(substitute.getCounselorId());

        return CounselorAppointmentResponse.builder()
                .appointmentId(ap.getAppointmentId())
                .status(ap.getStatus())
                .profileId(ap.getProfile() != null ? ap.getProfile().getProfileId() : null)
                .availabilityId(ap.getAvailability() != null ? ap.getAvailability().getAvailabilityId() : null)
                .startTime(ap.getStartTime())
                .endTime(ap.getEndTime())
                .location(ap.getLocation())
                .reason(ap.getReason())
                .rescheduleNote(ap.getRescheduleNote())
                .cancelledReason(ap.getCancelledReason())
                .cancelledAt(ap.getCancelledAt())
                .confirmedAt(ap.getConfirmedAt())
                .createdAt(ap.getCreatedAt())
                .student(student == null ? null : StudentSummaryDto.builder()
                        .studentId(student.getStudentId())
                        .studentCode(student.getStudentCode())
                        .fullName(student.getFullName())
                        .faculty(student.getFaculty())
                        .phoneNumber(student.getPhoneNumber())
                        .isPhoneVerified(student.getIsPhoneVerified())
                        .build())
                .counselor(toCounselorSummary(counselor))
                .substitute(toCounselorSummary(substitute))
                .substituteForMe(substituteForMe)
                .cancelledByRole(ap.getCancelledBy() != null ? ap.getCancelledBy().getRole() : null)
                .sessionId(sessionId)
                .needsSessionNote(computeNeedsSessionNote(ap, sessionId))
                .build();
    }

    /**
     * Lịch hẹn cần ghi nhận kết quả/phiên tham vấn:
     * - Chưa có Counseling_Session hiệu lực; và
     * - Đang ở trạng thái COMPLETED (bắt buộc ghi phiên), hoặc CONFIRMED nhưng đã đến/qua giờ hẹn.
     */
    static boolean computeNeedsSessionNote(Appointment ap, Integer sessionId) {
        if (sessionId != null) {
            return false;
        }
        AppointmentStatus status = ap.getStatus();
        if (status == AppointmentStatus.COMPLETED) {
            return true;
        }
        return status == AppointmentStatus.CONFIRMED
                && ap.getStartTime() != null
                && !ap.getStartTime().isAfter(LocalDateTime.now(TimeConfig.DEFAULT_ZONE));
    }

    static CounselorSummaryDto toCounselorSummary(Counselor counselor) {
        if (counselor == null) {
            return null;
        }
        return CounselorSummaryDto.builder()
                .counselorId(counselor.getCounselorId())
                .fullName(counselor.getFullName())
                .build();
    }
}
