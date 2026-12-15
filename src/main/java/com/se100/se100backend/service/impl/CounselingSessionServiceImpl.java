package com.se100.se100backend.service.impl;


import com.se100.se100backend.config.TimeConfig;import com.se100.se100backend.dto.appointment.CounselorAppointmentResponse;
import com.se100.se100backend.dto.session.CounselingSessionDetailResponse;
import com.se100.se100backend.dto.session.SaveSessionRequest;
import com.se100.se100backend.dto.session.SessionNoteVersionResponse;
import com.se100.se100backend.dto.session.SessionWorkspaceResponse;
import com.se100.se100backend.entity.Appointment;
import com.se100.se100backend.entity.CounselingSession;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.SessionNoteVersion;
import com.se100.se100backend.entity.SupportPlan;
import com.se100.se100backend.entity.SupportProfile;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.ProfileStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.AppointmentRepository;
import com.se100.se100backend.repository.CounselingSessionRepository;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.SessionNoteVersionRepository;
import com.se100.se100backend.repository.SupportPlanRepository;
import com.se100.se100backend.repository.SupportProfileRepository;
import com.se100.se100backend.service.CounselingSessionService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class CounselingSessionServiceImpl implements CounselingSessionService {

    static final String ACTION_SAVE_SESSION_NOTE = "COUNSELOR_SAVE_SESSION_NOTE";

    private final AppointmentRepository appointmentRepository;
    private final CounselorRepository counselorRepository;
    private final CounselingSessionRepository counselingSessionRepository;
    private final SessionNoteVersionRepository sessionNoteVersionRepository;
    private final SupportProfileRepository supportProfileRepository;
    private final SupportPlanRepository supportPlanRepository;
    private final SystemLogService systemLogService;

    @Override
    @Transactional(readOnly = true)
    public SessionWorkspaceResponse getWorkspace(User counselorUser, Integer appointmentId) {
        Counselor counselor = CounselorAppointmentServiceImpl.requireCounselor(counselorRepository, counselorUser);
        Appointment appointment = CounselorAppointmentServiceImpl.requireOwnedAppointment(
                appointmentRepository, counselor.getCounselorId(), appointmentId);

        Optional<CounselingSession> sessionOpt = counselingSessionRepository.findByAppointmentIdWithDetails(appointmentId);
        CounselingSession session = sessionOpt.orElse(null);

        List<SessionNoteVersion> versionsDesc = session != null
                ? sessionNoteVersionRepository.findAllBySessionIdOrderByVersionDesc(session.getSessionId())
                : List.of();

        SupportProfile profile = resolveExistingProfile(session, appointment);
        String latestPlan = profile != null
                ? supportPlanRepository.findLatestByProfileId(profile.getProfileId()).map(SupportPlan::getPlan).orElse(null)
                : null;

        boolean canEdit = session != null
                ? counselor.getCounselorId().equals(session.getCreatedBy().getCounselorId())
                : (appointment.getStatus() == AppointmentStatus.CONFIRMED || appointment.getStatus() == AppointmentStatus.COMPLETED);

        return buildWorkspaceResponse(appointment, counselor.getCounselorId(), session, versionsDesc, canEdit, latestPlan);
    }

    @Override
    @Transactional
    public SessionWorkspaceResponse saveSession(User counselorUser, Integer appointmentId, SaveSessionRequest request) {
        Counselor counselor = CounselorAppointmentServiceImpl.requireCounselor(counselorRepository, counselorUser);
        Appointment appointment = CounselorAppointmentServiceImpl.requireOwnedAppointment(
                appointmentRepository, counselor.getCounselorId(), appointmentId);

        LocalDateTime effectiveStart = request.getSessionStart() != null
                ? request.getSessionStart()
                : appointment.getStartTime();
        if (request.getSessionEnd() != null && !request.getSessionEnd().isAfter(effectiveStart)) {
            throw new AppException(ErrorCode.SESSION_TIME_INVALID);
        }

        Optional<CounselingSession> existingSessionOpt = counselingSessionRepository.findByAppointmentIdWithDetails(appointmentId);
        CounselingSession session;
        SupportProfile profile;

        if (existingSessionOpt.isPresent()) {
            session = existingSessionOpt.get();
            // FR-25: chỉ người tạo buổi tham vấn mới được ghi thêm phiên bản ghi chú
            if (!counselor.getCounselorId().equals(session.getCreatedBy().getCounselorId())) {
                throw new AppException(ErrorCode.SESSION_EDIT_FORBIDDEN);
            }
            profile = session.getProfile();
        } else {
            AppointmentStatus status = appointment.getStatus();
            if (status != AppointmentStatus.CONFIRMED && status != AppointmentStatus.COMPLETED) {
                throw new AppException(ErrorCode.APPOINTMENT_STATUS_INVALID,
                        "Chỉ có thể ghi phiên tham vấn cho lịch hẹn đã xác nhận hoặc đã hoàn thành");
            }
            if (status == AppointmentStatus.CONFIRMED && LocalDateTime.now(TimeConfig.DEFAULT_ZONE).isBefore(appointment.getStartTime())) {
                throw new AppException(ErrorCode.APPOINTMENT_NOT_STARTED_YET);
            }

            profile = resolveOrCreateProfile(appointment, counselor);
            if (appointment.getProfile() == null) {
                appointment.setProfile(profile);
            }
            if (status != AppointmentStatus.COMPLETED) {
                appointment.setStatus(AppointmentStatus.COMPLETED);
            }

            // Bắt buộc flush COMPLETED trước khi chèn CounselingSession để thỏa trigger DB fn_session_rules
            appointment = appointmentRepository.saveAndFlush(appointment);

            session = counselingSessionRepository.saveAndFlush(CounselingSession.builder()
                    .appointment(appointment)
                    .profile(profile)
                    .student(appointment.getStudent())
                    .sessionTime(effectiveStart)
                    .createdBy(counselor)
                    .build());
            appointment.setSession(session);
        }

        List<SessionNoteVersion> previousDesc = sessionNoteVersionRepository.findAllBySessionIdOrderByVersionDesc(session.getSessionId());
        int nextVersion = previousDesc.isEmpty() ? 1 : previousDesc.get(0).getVersion() + 1;

        LocalDateTime nextAppointmentDateTime = request.getNextAppointmentDate() != null
                ? request.getNextAppointmentDate().atTime(9, 0)
                : null;

        SessionNoteVersion savedNote = sessionNoteVersionRepository.saveAndFlush(SessionNoteVersion.builder()
                .session(session)
                .version(nextVersion)
                .content(request.getContent().trim())
                .assessment(trimToNull(request.getAssessment()))
                .sharedInstructions(trimToNull(request.getSharedInstructions()))
                .nextAppointmentDate(nextAppointmentDateTime)
                .editedBy(counselor)
                .build());

        Optional<SupportPlan> latestPlanOpt = supportPlanRepository.findLatestByProfileId(profile.getProfileId());
        String latestPlanText = latestPlanOpt.map(SupportPlan::getPlan).orElse(null);
        LocalDate latestFollowUpDate = latestPlanOpt.map(SupportPlan::getNextFollowUpDate).orElse(null);
        String requestedPlan = trimToNull(request.getFollowUpPlan());
        LocalDate requestedNextDate = request.getNextAppointmentDate();

        boolean planChanged = requestedPlan != null && !requestedPlan.equals(latestPlanText);
        boolean dateChanged = requestedNextDate != null && !requestedNextDate.equals(latestFollowUpDate);

        if (planChanged || dateChanged) {
            int nextPlanVersion = latestPlanOpt.map(p -> p.getVersion() + 1).orElse(1);
            String resolvedPlan = requestedPlan != null ? requestedPlan : latestPlanText;
            LocalDate resolvedNextDate = requestedNextDate != null ? requestedNextDate : latestFollowUpDate;
            SupportPlan savedPlan = supportPlanRepository.saveAndFlush(SupportPlan.builder()
                    .profile(profile)
                    .version(nextPlanVersion)
                    .plan(resolvedPlan)
                    .nextFollowUpDate(resolvedNextDate)
                    .updatedBy(counselor)
                    .build());
            latestPlanText = savedPlan.getPlan();
        }

        List<SessionNoteVersion> updatedDesc = new ArrayList<>(previousDesc.size() + 1);
        updatedDesc.add(savedNote);
        updatedDesc.addAll(previousDesc);

        systemLogService.log(counselorUser, ACTION_SAVE_SESSION_NOTE, "Counseling_Sessions",
                session.getSessionId(), LogResult.SUCCESS, "Phiên bản " + savedNote.getVersion());

        return buildWorkspaceResponse(appointment, counselor.getCounselorId(), session, updatedDesc, true, latestPlanText);
    }

    private SupportProfile resolveExistingProfile(CounselingSession session, Appointment appointment) {
        if (session != null && session.getProfile() != null) {
            return session.getProfile();
        }
        if (appointment.getProfile() != null) {
            return appointment.getProfile();
        }
        return supportProfileRepository.findFirstActiveByStudentId(appointment.getStudent().getStudentId()).orElse(null);
    }

    private SupportProfile resolveOrCreateProfile(Appointment appointment, Counselor counselor) {
        if (appointment.getProfile() != null) {
            return appointment.getProfile();
        }
        Optional<SupportProfile> activeOpt = supportProfileRepository.findFirstActiveByStudentId(
                appointment.getStudent().getStudentId());
        if (activeOpt.isPresent()) {
            return activeOpt.get();
        }
        // Trigger DB fn_profile_assignment tự tạo Profile_Assignments khi chèn Support_Profiles
        return supportProfileRepository.saveAndFlush(SupportProfile.builder()
                .student(appointment.getStudent())
                .assignedCounselor(counselor)
                .receivedDate(LocalDate.now(TimeConfig.DEFAULT_ZONE))
                .status(ProfileStatus.IN_PROGRESS)
                .build());
    }

    private static SessionWorkspaceResponse buildWorkspaceResponse(Appointment appointment,
                                                                   Integer currentCounselorId,
                                                                   CounselingSession session,
                                                                   List<SessionNoteVersion> versionsDesc,
                                                                   boolean canEdit,
                                                                   String latestPlan) {
        CounselorAppointmentResponse appointmentDto = CounselorAppointmentServiceImpl.toResponse(appointment, currentCounselorId);
        CounselingSessionDetailResponse sessionDto = null;

        if (session != null) {
            List<SessionNoteVersionResponse> versionDtosAsc = versionsDesc.stream()
                    .sorted(Comparator.comparing(SessionNoteVersion::getVersion))
                    .map(CounselingSessionServiceImpl::toNoteResponse)
                    .toList();
            SessionNoteVersionResponse latestDto = versionDtosAsc.isEmpty()
                    ? null
                    : versionDtosAsc.get(versionDtosAsc.size() - 1);

            sessionDto = CounselingSessionDetailResponse.builder()
                    .sessionId(session.getSessionId())
                    .appointmentId(appointment.getAppointmentId())
                    .profileId(session.getProfile().getProfileId())
                    .studentId(session.getStudent().getStudentId())
                    .sessionTime(session.getSessionTime())
                    .createdBy(session.getCreatedBy().getCounselorId())
                    .createdAt(session.getCreatedAt())
                    .latest(latestDto)
                    .versions(versionDtosAsc)
                    .build();
        }

        return SessionWorkspaceResponse.builder()
                .appointment(appointmentDto)
                .session(sessionDto)
                .canEdit(canEdit)
                .latestPlan(latestPlan)
                .build();
    }

    private static SessionNoteVersionResponse toNoteResponse(SessionNoteVersion note) {
        Counselor editor = note.getEditedBy();
        return SessionNoteVersionResponse.builder()
                .versionId(note.getVersionId())
                .sessionId(note.getSession().getSessionId())
                .version(note.getVersion())
                .content(note.getContent())
                .assessment(note.getAssessment())
                .sharedInstructions(note.getSharedInstructions())
                .nextAppointmentDate(note.getNextAppointmentDate())
                .editedBy(editor != null ? editor.getCounselorId() : null)
                .editor(CounselorAppointmentServiceImpl.toCounselorSummary(editor))
                .editedAt(note.getEditedAt())
                .build();
    }

    private static String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }
}
