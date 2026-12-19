package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.session.SaveSessionRequest;
import com.se100.se100backend.dto.session.SessionWorkspaceResponse;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.ProfileStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.event.AppointmentStatusChangedEvent;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CounselingSessionServiceImplTest {

    private AppointmentRepository appointmentRepository;
    private CounselorRepository counselorRepository;
    private CounselorAvailabilityRepository counselorAvailabilityRepository;
    private CounselingSessionRepository counselingSessionRepository;
    private SessionNoteVersionRepository sessionNoteVersionRepository;
    private SupportProfileRepository supportProfileRepository;
    private SupportPlanRepository supportPlanRepository;
    private ApplicationEventPublisher eventPublisher;
    private SystemLogService systemLogService;
    private CounselingSessionServiceImpl service;

    private final User counselorUser = User.builder().userId(7).role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
    private final User otherCounselorUser = User.builder().userId(8).role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();

    private Counselor counselor;
    private Counselor otherCounselor;
    private Student student;
    private CounselorAvailability slot;

    @BeforeEach
    void setUp() {
        appointmentRepository = mock(AppointmentRepository.class);
        counselorRepository = mock(CounselorRepository.class);
        counselorAvailabilityRepository = mock(CounselorAvailabilityRepository.class);
        counselingSessionRepository = mock(CounselingSessionRepository.class);
        sessionNoteVersionRepository = mock(SessionNoteVersionRepository.class);
        supportProfileRepository = mock(SupportProfileRepository.class);
        supportPlanRepository = mock(SupportPlanRepository.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        systemLogService = mock(SystemLogService.class);

        service = new CounselingSessionServiceImpl(
                appointmentRepository,
                counselorRepository,
                counselorAvailabilityRepository,
                counselingSessionRepository,
                sessionNoteVersionRepository,
                supportProfileRepository,
                supportPlanRepository,
                eventPublisher,
                systemLogService
        );

        counselor = Counselor.builder().counselorId(7).user(counselorUser).fullName("ThS. Trần Minh Tâm").build();
        otherCounselor = Counselor.builder().counselorId(8).user(otherCounselorUser).fullName("ThS. Lê Hoàng").build();
        student = Student.builder().studentId(10).studentCode("21522648").fullName("Nguyễn Hữu Tính").build();
        slot = CounselorAvailability.builder().availabilityId(55).counselor(counselor)
                .startTime(LocalDateTime.now().minusHours(2)).endTime(LocalDateTime.now().minusHours(1)).build();

        when(counselorRepository.findById(7)).thenReturn(Optional.of(counselor));
        when(counselorRepository.findById(8)).thenReturn(Optional.of(otherCounselor));
        when(appointmentRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        when(supportProfileRepository.saveAndFlush(any())).thenAnswer(inv -> {
            SupportProfile p = inv.getArgument(0);
            if (p.getProfileId() == null) {
                p.setProfileId(301);
            }
            return p;
        });
        when(counselingSessionRepository.saveAndFlush(any())).thenAnswer(inv -> {
            CounselingSession cs = inv.getArgument(0);
            if (cs.getSessionId() == null) {
                cs.setSessionId(201);
            }
            return cs;
        });
        when(sessionNoteVersionRepository.saveAndFlush(any())).thenAnswer(inv -> {
            SessionNoteVersion note = inv.getArgument(0);
            if (note.getVersionId() == null) {
                note.setVersionId(500 + note.getVersion());
            }
            if (note.getEditedAt() == null) {
                note.setEditedAt(LocalDateTime.now());
            }
            return note;
        });
        when(supportPlanRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private Appointment buildAppointment(AppointmentStatus status, LocalDateTime startTime) {
        return Appointment.builder()
                .appointmentId(100)
                .student(student)
                .counselor(counselor)
                .availability(slot)
                .status(status)
                .startTime(startTime)
                .endTime(startTime.plusMinutes(50))
                .location("Phòng A1.204")
                .build();
    }

    private void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(expected);
    }

    @Test
    void saveSession_firstTimeAutoCreatesProfileFlushesCompletedBeforeSessionAndSavesPlan() {
        LocalDateTime start = LocalDateTime.now().minusHours(2);
        Appointment ap = buildAppointment(AppointmentStatus.CONFIRMED, start);
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(ap));
        when(counselingSessionRepository.findByAppointmentIdWithDetails(100)).thenReturn(Optional.empty());
        when(supportProfileRepository.findFirstActiveByStudentId(10)).thenReturn(Optional.empty());
        when(sessionNoteVersionRepository.findAllBySessionIdOrderByVersionDesc(201)).thenReturn(List.of());
        when(supportPlanRepository.findLatestByProfileId(301)).thenReturn(Optional.empty());

        SaveSessionRequest req = SaveSessionRequest.builder()
                .sessionStart(start)
                .sessionEnd(start.plusMinutes(50))
                .content("  Trao đổi áp lực thi cử  ")
                .assessment("  Lo âu mức độ nhẹ  ")
                .sharedInstructions("  Hít thở 4-7-8 mỗi tối  ")
                .followUpPlan("  Hẹn tái khám tuần tới  ")
                .nextAppointmentDate(LocalDate.now().plusDays(7))
                .build();

        SessionWorkspaceResponse resp = service.saveSession(counselorUser, 100, req);

        // Kiểm tra thứ tự bắt buộc cho DB trigger fn_session_rules: COMPLETED phải flush trước khi tạo CounselingSession
        InOrder inOrder = inOrder(appointmentRepository, counselingSessionRepository);
        inOrder.verify(appointmentRepository).saveAndFlush(argThat(savedAp -> savedAp.getStatus() == AppointmentStatus.COMPLETED));
        inOrder.verify(counselingSessionRepository).saveAndFlush(any(CounselingSession.class));

        verify(supportProfileRepository).saveAndFlush(any(SupportProfile.class));
        verify(supportPlanRepository).saveAndFlush(argThat(plan ->
                plan.getVersion() == 1 && "Hẹn tái khám tuần tới".equals(plan.getPlan())));
        verify(systemLogService).log(counselorUser, CounselingSessionServiceImpl.ACTION_SAVE_SESSION_NOTE,
                "Counseling_Sessions", 201, LogResult.SUCCESS, "Phiên bản 1");

        assertThat(resp.isCanEdit()).isTrue();
        assertThat(resp.getLatestPlan()).isEqualTo("Hẹn tái khám tuần tới");
        assertThat(resp.getAppointment().getStatus()).isEqualTo(AppointmentStatus.COMPLETED);
        assertThat(resp.getAppointment().getSessionId()).isEqualTo(201);
        assertThat(resp.getAppointment().isNeedsSessionNote()).isFalse();
        assertThat(resp.getSession().getLatest().getVersion()).isEqualTo(1);
        assertThat(resp.getSession().getLatest().getSharedInstructions()).isEqualTo("Hít thở 4-7-8 mỗi tối");
    }

    @Test
    void saveSession_secondTimeAppendsVersionWithoutCreatingNewSession() {
        Appointment ap = buildAppointment(AppointmentStatus.COMPLETED, LocalDateTime.now().minusHours(2));
        SupportProfile profile = SupportProfile.builder().profileId(301).student(student).assignedCounselor(counselor)
                .status(ProfileStatus.IN_PROGRESS).receivedDate(LocalDate.now()).build();
        CounselingSession existingSession = CounselingSession.builder()
                .sessionId(201).appointment(ap).profile(profile).student(student)
                .sessionTime(ap.getStartTime()).createdBy(counselor).build();
        ap.setProfile(profile);
        ap.setSession(existingSession);

        SessionNoteVersion v1 = SessionNoteVersion.builder()
                .versionId(501).session(existingSession).version(1).content("Bản 1")
                .editedBy(counselor).editedAt(LocalDateTime.now().minusMinutes(30)).build();

        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(ap));
        when(counselingSessionRepository.findByAppointmentIdWithDetails(100)).thenReturn(Optional.of(existingSession));
        when(sessionNoteVersionRepository.findAllBySessionIdOrderByVersionDesc(201)).thenReturn(List.of(v1));
        when(supportPlanRepository.findLatestByProfileId(301)).thenReturn(Optional.empty());

        SaveSessionRequest req = SaveSessionRequest.builder()
                .content("Cập nhật lần 2")
                .sharedInstructions("")
                .build();

        SessionWorkspaceResponse resp = service.saveSession(counselorUser, 100, req);

        verify(counselingSessionRepository, never()).saveAndFlush(any());
        verify(sessionNoteVersionRepository).saveAndFlush(argThat(note ->
                note.getVersion() == 2 && note.getSharedInstructions() == null));
        assertThat(resp.getSession().getLatest().getVersion()).isEqualTo(2);
        assertThat(resp.getSession().getVersions()).extracting("version").containsExactly(1, 2);
    }

    @Test
    void saveSession_doesNotDuplicateSupportPlanWhenPlanBlankAndDateUnchanged() {
        Appointment ap = buildAppointment(AppointmentStatus.COMPLETED, LocalDateTime.now().minusHours(2));
        SupportProfile profile = SupportProfile.builder().profileId(301).student(student).assignedCounselor(counselor)
                .status(ProfileStatus.IN_PROGRESS).receivedDate(LocalDate.now()).build();
        CounselingSession existingSession = CounselingSession.builder()
                .sessionId(201).appointment(ap).profile(profile).student(student)
                .sessionTime(ap.getStartTime()).createdBy(counselor).build();
        ap.setProfile(profile);
        ap.setSession(existingSession);

        SessionNoteVersion v1 = SessionNoteVersion.builder()
                .versionId(501).session(existingSession).version(1).content("Bản 1")
                .editedBy(counselor).editedAt(LocalDateTime.now().minusMinutes(30)).build();
        LocalDate sameNextDate = LocalDate.of(2026, 12, 7);

        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(ap));
        when(counselingSessionRepository.findByAppointmentIdWithDetails(100)).thenReturn(Optional.of(existingSession));
        when(sessionNoteVersionRepository.findAllBySessionIdOrderByVersionDesc(201)).thenReturn(List.of(v1));
        when(supportPlanRepository.findLatestByProfileId(301)).thenReturn(Optional.of(
                SupportPlan.builder().planId(1).profile(profile).version(1).plan("Kế hoạch cũ")
                        .nextFollowUpDate(sameNextDate).updatedBy(counselor).build()));

        SaveSessionRequest req = SaveSessionRequest.builder()
                .content("Chỉnh sửa nội dung không đổi kế hoạch")
                .followUpPlan("   ")
                .nextAppointmentDate(sameNextDate)
                .build();

        SessionWorkspaceResponse resp = service.saveSession(counselorUser, 100, req);

        verify(supportPlanRepository, never()).saveAndFlush(any());
        assertThat(resp.getLatestPlan()).isEqualTo("Kế hoạch cũ");
    }

    @Test
    void saveSession_rejectsBeforeStartWrongStatusBadTimeOrDifferentEditor() {
        Appointment futureAp = buildAppointment(AppointmentStatus.CONFIRMED, LocalDateTime.now().plusHours(2));
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(futureAp));
        when(counselingSessionRepository.findByAppointmentIdWithDetails(100)).thenReturn(Optional.empty());
        assertError(() -> service.saveSession(counselorUser, 100, SaveSessionRequest.builder().content("ABC").build()),
                ErrorCode.APPOINTMENT_NOT_STARTED_YET);

        Appointment pendingAp = buildAppointment(AppointmentStatus.PENDING, LocalDateTime.now().minusHours(1));
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(pendingAp));
        assertError(() -> service.saveSession(counselorUser, 100, SaveSessionRequest.builder().content("ABC").build()),
                ErrorCode.APPOINTMENT_STATUS_INVALID);

        LocalDateTime start = LocalDateTime.now().minusHours(2);
        Appointment confirmedPast = buildAppointment(AppointmentStatus.CONFIRMED, start);
        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(confirmedPast));
        assertError(() -> service.saveSession(counselorUser, 100, SaveSessionRequest.builder()
                        .sessionStart(start).sessionEnd(start.minusMinutes(10)).content("ABC").build()),
                ErrorCode.SESSION_TIME_INVALID);

        // Chuyên viên dạy thay không phải createdBy thì bị chặn khi sửa ghi chú đã có
        SupportProfile profile = SupportProfile.builder().profileId(301).student(student).assignedCounselor(counselor).build();
        CounselingSession existingSession = CounselingSession.builder()
                .sessionId(201).appointment(confirmedPast).profile(profile).student(student).createdBy(counselor).build();
        confirmedPast.setSubstituteCounselor(otherCounselor);
        when(counselingSessionRepository.findByAppointmentIdWithDetails(100)).thenReturn(Optional.of(existingSession));
        assertError(() -> service.saveSession(otherCounselorUser, 100, SaveSessionRequest.builder().content("ABC").build()),
                ErrorCode.SESSION_EDIT_FORBIDDEN);
    }

    @Test
    void getWorkspace_computesCanEditCorrectlyForCreatorVsSubstituteViewer() {
        Appointment ap = buildAppointment(AppointmentStatus.COMPLETED, LocalDateTime.now().minusHours(2));
        ap.setSubstituteCounselor(otherCounselor);
        SupportProfile profile = SupportProfile.builder().profileId(301).student(student).assignedCounselor(counselor).build();
        CounselingSession existingSession = CounselingSession.builder()
                .sessionId(201).appointment(ap).profile(profile).student(student)
                .sessionTime(ap.getStartTime()).createdBy(counselor).build();
        SessionNoteVersion v1 = SessionNoteVersion.builder()
                .versionId(501).session(existingSession).version(1).content("Nội dung kín").editedBy(counselor).build();

        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(ap));
        when(counselingSessionRepository.findByAppointmentIdWithDetails(100)).thenReturn(Optional.of(existingSession));
        when(sessionNoteVersionRepository.findAllBySessionIdOrderByVersionDesc(201)).thenReturn(List.of(v1));
        when(supportPlanRepository.findLatestByProfileId(301)).thenReturn(Optional.of(
                SupportPlan.builder().planId(1).profile(profile).version(1).plan("Theo dõi 2 tuần").updatedBy(counselor).build()));

        assertThat(service.getWorkspace(counselorUser, 100).isCanEdit()).isTrue();

        SessionWorkspaceResponse viewerResp = service.getWorkspace(otherCounselorUser, 100);
        assertThat(viewerResp.isCanEdit()).isFalse();
        assertThat(viewerResp.getLatestPlan()).isEqualTo("Theo dõi 2 tuần");
    }

    @Test
    void saveSession_withNextAvailabilityId_booksConfirmedFollowUpAndAvoidsDuplicateOnEdit() {
        Appointment ap = buildAppointment(AppointmentStatus.COMPLETED, LocalDateTime.now().minusHours(2));
        SupportProfile profile = SupportProfile.builder().profileId(301).student(student).assignedCounselor(counselor)
                .status(ProfileStatus.IN_PROGRESS).receivedDate(LocalDate.now()).build();
        CounselingSession existingSession = CounselingSession.builder()
                .sessionId(201).appointment(ap).profile(profile).student(student)
                .sessionTime(ap.getStartTime()).createdBy(counselor).build();
        ap.setProfile(profile);
        ap.setSession(existingSession);

        LocalDateTime nextStart = LocalDateTime.now().plusDays(5);
        CounselorAvailability nextSlot = CounselorAvailability.builder()
                .availabilityId(99).counselor(counselor).startTime(nextStart).endTime(nextStart.plusMinutes(50))
                .location("Phòng B2.101").build();

        when(appointmentRepository.findByIdWithCounselorDetails(100)).thenReturn(Optional.of(ap));
        when(counselingSessionRepository.findByAppointmentIdWithDetails(100)).thenReturn(Optional.of(existingSession));
        when(sessionNoteVersionRepository.findAllBySessionIdOrderByVersionDesc(201)).thenReturn(List.of());
        when(supportPlanRepository.findLatestByProfileId(301)).thenReturn(Optional.empty());
        when(counselorAvailabilityRepository.findById(99)).thenReturn(Optional.of(nextSlot));
        when(counselorAvailabilityRepository.findBookedIds(List.of(99))).thenReturn(List.of());
        when(appointmentRepository.existsStudentOverlap(eq(10), any(), any(), any())).thenReturn(false);

        List<AppointmentStatus> statuses = new java.util.ArrayList<>();
        when(appointmentRepository.saveAndFlush(any(Appointment.class))).thenAnswer(inv -> {
            Appointment a = inv.getArgument(0);
            statuses.add(a.getStatus());
            if (a.getAppointmentId() == null) a.setAppointmentId(500);
            return a;
        });

        SaveSessionRequest req = SaveSessionRequest.builder()
                .content("Cần theo dõi thêm")
                .followUpPlan("Hẹn lại buổi tham vấn tiếp theo")
                .nextAvailabilityId(99)
                .build();

        SessionWorkspaceResponse first = service.saveSession(counselorUser, 100, req);
        assertThat(statuses).containsExactly(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED);
        assertThat(first.getFollowUpAppointment()).isNotNull();
        assertThat(first.getFollowUpAppointment().getAppointmentId()).isEqualTo(500);
        assertThat(first.getFollowUpAppointment().getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        verify(eventPublisher, times(1)).publishEvent(any(AppointmentStatusChangedEvent.class));

        // Saving note again with same nextAvailabilityId reuses existing followUpAppointment
        service.saveSession(counselorUser, 100, req);
        verify(eventPublisher, times(1)).publishEvent(any(AppointmentStatusChangedEvent.class));
        verify(appointmentRepository, times(2)).saveAndFlush(any(Appointment.class));
    }
}
