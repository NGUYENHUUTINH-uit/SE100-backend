package com.se100.se100backend.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.se100.se100backend.dto.supportprofile.CounselorProfileDetailResponse;
import com.se100.se100backend.dto.supportprofile.CounselorProfileListItemResponse;
import com.se100.se100backend.dto.supportprofile.CreateSupportProfileRequest;
import com.se100.se100backend.dto.supportprofile.UpdateSupportProfileStatusRequest;
import com.se100.se100backend.dto.supportprofile.UpdateSupportProfileSummaryRequest;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.ProfileStatus;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CounselorSupportProfileServiceImplTest {

    @Mock
    private SupportProfileRepository supportProfileRepository;
    @Mock
    private CounselorRepository counselorRepository;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private SupportPlanRepository supportPlanRepository;
    @Mock
    private ProfileAssignmentRepository profileAssignmentRepository;
    @Mock
    private CounselingSessionRepository counselingSessionRepository;
    @Mock
    private SessionNoteVersionRepository sessionNoteVersionRepository;
    @Mock
    private AppointmentRepository appointmentRepository;
    @Mock
    private SupportRequestRepository supportRequestRepository;
    @Mock
    private SurveyResultRepository surveyResultRepository;
    @Mock
    private SystemLogService systemLogService;

    private CounselorSupportProfileServiceImpl service;
    private User counselorUser;
    private Counselor counselor;
    private Student student;
    private SupportProfile profile;

    @BeforeEach
    void setUp() {
        service = new CounselorSupportProfileServiceImpl(
                supportProfileRepository,
                counselorRepository,
                studentRepository,
                supportPlanRepository,
                profileAssignmentRepository,
                counselingSessionRepository,
                sessionNoteVersionRepository,
                appointmentRepository,
                supportRequestRepository,
                surveyResultRepository,
                systemLogService,
                new ObjectMapper()
        );

        counselorUser = User.builder()
                .userId(101)
                .username("cv101")
                .role(UserRole.COUNSELOR)
                .status(UserStatus.ACTIVE)
                .build();

        counselor = Counselor.builder()
                .counselorId(101)
                .fullName("ThS. Nguyễn Thị Lan")
                .specialization("Tâm lý học đường")
                .internalPhone("101")
                .build();

        student = Student.builder()
                .studentId(201)
                .studentCode("21522648")
                .fullName("Trương Tiến")
                .faculty("Kỹ thuật Phần mềm")
                .major("KTPM")
                .email("21522648@gm.uit.edu.vn")
                .phoneNumber("0987654321")
                .isPhoneVerified(true)
                .build();

        profile = SupportProfile.builder()
                .profileId(501)
                .student(student)
                .assignedCounselor(counselor)
                .receivedDate(LocalDate.of(2026, 11, 20))
                .status(ProfileStatus.IN_PROGRESS)
                .summary("Sinh viên gặp áp lực học tập và mất ngủ nhẹ.")
                .build();
    }

    @Test
    void listProfiles_counselorNotFound_throwsException() {
        when(counselorRepository.findById(101)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.listProfiles(counselorUser, null, null))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.COUNSELOR_NOT_FOUND);
    }

    @Test
    void listProfiles_success_returnsListFiltered() {
        when(counselorRepository.findById(101)).thenReturn(Optional.of(counselor));
        when(supportProfileRepository.findAllByCounselorIdWithDetails(101)).thenReturn(List.of(profile));
        when(supportPlanRepository.findLatestByProfileId(501)).thenReturn(Optional.empty());
        when(counselingSessionRepository.findAllByProfileIdWithDetails(501)).thenReturn(Collections.emptyList());
        when(appointmentRepository.findAllByProfileIdOrderByStartTimeDesc(501)).thenReturn(Collections.emptyList());
        when(supportRequestRepository.findAllByProfileIdOrStudentIdWithDetails(501, 201)).thenReturn(Collections.emptyList());

        List<CounselorProfileListItemResponse> result = service.listProfiles(counselorUser, null, "Trương Tiến");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getProfileId()).isEqualTo(501);
        assertThat(result.get(0).getFullName()).isEqualTo("Trương Tiến");
        assertThat(result.get(0).getStudentCode()).isEqualTo("21522648");
        assertThat(result.get(0).getStatus()).isEqualTo(ProfileStatus.IN_PROGRESS);
    }

    @Test
    void getProfileDetail_profileNotFound_throwsException() {
        when(counselorRepository.findById(101)).thenReturn(Optional.of(counselor));
        when(supportProfileRepository.findByIdWithDetails(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getProfileDetail(counselorUser, 999))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.PROFILE_NOT_FOUND);
    }

    @Test
    void getProfileDetail_notOwner_throwsAccessDenied() {
        Counselor anotherCounselor = Counselor.builder().counselorId(999).fullName("Chuyên viên khác").build();
        SupportProfile otherProfile = SupportProfile.builder()
                .profileId(502)
                .student(student)
                .assignedCounselor(anotherCounselor)
                .receivedDate(LocalDate.now())
                .status(ProfileStatus.IN_PROGRESS)
                .build();

        when(counselorRepository.findById(101)).thenReturn(Optional.of(counselor));
        when(supportProfileRepository.findByIdWithDetails(502)).thenReturn(Optional.of(otherProfile));

        assertThatThrownBy(() -> service.getProfileDetail(counselorUser, 502))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.PROFILE_ACCESS_DENIED);
    }

    @Test
    void getProfileDetail_success_mapsAllDetails() {
        when(counselorRepository.findById(101)).thenReturn(Optional.of(counselor));
        when(supportProfileRepository.findByIdWithDetails(501)).thenReturn(Optional.of(profile));
        when(supportPlanRepository.findLatestByProfileId(501)).thenReturn(Optional.empty());
        when(supportRequestRepository.findAllByProfileIdOrStudentIdWithDetails(501, 201)).thenReturn(Collections.emptyList());
        when(counselingSessionRepository.findAllByProfileIdWithDetails(501)).thenReturn(Collections.emptyList());
        when(appointmentRepository.findAllByProfileIdOrderByStartTimeDesc(501)).thenReturn(Collections.emptyList());
        when(surveyResultRepository.findAllActiveByStudentIdsWithSurveyOrderByCreatedAtDesc(List.of(201))).thenReturn(Collections.emptyList());
        when(profileAssignmentRepository.findAllByProfileIdWithCounselors(501)).thenReturn(Collections.emptyList());

        CounselorProfileDetailResponse detail = service.getProfileDetail(counselorUser, 501);

        assertThat(detail.getProfileId()).isEqualTo(501);
        assertThat(detail.getStudent().getStudentCode()).isEqualTo("21522648");
        assertThat(detail.getAssignedCounselor().getCounselorId()).isEqualTo(101);
        assertThat(detail.getSummary()).contains("áp lực học tập");
    }

    @Test
    void createProfile_studentNotFound_throwsException() {
        when(counselorRepository.findById(101)).thenReturn(Optional.of(counselor));
        when(studentRepository.findById(999)).thenReturn(Optional.empty());

        CreateSupportProfileRequest req = CreateSupportProfileRequest.builder().studentId(999).build();

        assertThatThrownBy(() -> service.createProfile(counselorUser, req))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.STUDENT_NOT_FOUND);
    }

    @Test
    void createProfile_alreadyActive_throwsConflict() {
        when(counselorRepository.findById(101)).thenReturn(Optional.of(counselor));
        when(studentRepository.findById(201)).thenReturn(Optional.of(student));
        when(supportProfileRepository.findFirstActiveByStudentId(201)).thenReturn(Optional.of(profile));

        CreateSupportProfileRequest req = CreateSupportProfileRequest.builder().studentId(201).build();

        assertThatThrownBy(() -> service.createProfile(counselorUser, req))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.STUDENT_PROFILE_ALREADY_EXISTS);
    }

    @Test
    void createProfile_ownActiveProfile_linksRequestInsteadOfFailing() {
        when(counselorRepository.findById(101)).thenReturn(Optional.of(counselor));
        when(studentRepository.findById(201)).thenReturn(Optional.of(student));
        when(supportProfileRepository.findFirstActiveByStudentId(201)).thenReturn(Optional.of(profile));
        SupportRequest req = SupportRequest.builder().requestId(1002).student(student)
                .source(RequestSource.NORMAL).status(RequestStatus.ACKNOWLEDGED).build();
        when(supportRequestRepository.findById(1002)).thenReturn(Optional.of(req));

        CounselorProfileDetailResponse resp = service.createProfile(counselorUser,
                CreateSupportProfileRequest.builder().studentId(201).linkRequestId(1002).build());

        assertThat(resp.getProfileId()).isEqualTo(501);
        assertThat(req.getProfile()).isEqualTo(profile);
        verify(supportProfileRepository, org.mockito.Mockito.never()).save(any(SupportProfile.class));
    }

    @Test
    void createProfile_activeProfileOfOtherCounselor_throwsConflictWithOwnerName() {
        Counselor other = Counselor.builder().counselorId(102).fullName("ThS. Trần Văn B").build();
        SupportProfile othersProfile = SupportProfile.builder().profileId(502).student(student)
                .assignedCounselor(other).status(ProfileStatus.IN_PROGRESS).build();
        when(counselorRepository.findById(101)).thenReturn(Optional.of(counselor));
        when(studentRepository.findById(201)).thenReturn(Optional.of(student));
        when(supportProfileRepository.findFirstActiveByStudentId(201)).thenReturn(Optional.of(othersProfile));

        assertThatThrownBy(() -> service.createProfile(counselorUser,
                CreateSupportProfileRequest.builder().studentId(201).linkRequestId(1002).build()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("ThS. Trần Văn B")
                .extracting("errorCode")
                .isEqualTo(ErrorCode.STUDENT_PROFILE_ALREADY_EXISTS);
        verify(supportRequestRepository, org.mockito.Mockito.never()).findById(any());
    }

    @Test
    void createProfile_success_savesProfile() {
        when(counselorRepository.findById(101)).thenReturn(Optional.of(counselor));
        when(studentRepository.findById(201)).thenReturn(Optional.of(student));
        when(supportProfileRepository.findFirstActiveByStudentId(201)).thenReturn(Optional.empty());

        SupportProfile created = SupportProfile.builder()
                .profileId(601)
                .student(student)
                .assignedCounselor(counselor)
                .receivedDate(LocalDate.now())
                .status(ProfileStatus.IN_PROGRESS)
                .summary("Tạo mới hồ sơ hỗ trợ")
                .build();
        when(supportProfileRepository.save(any(SupportProfile.class))).thenReturn(created);

        SupportRequest req = SupportRequest.builder()
                .requestId(1001)
                .student(student)
                .requestCode("YC-20261121-QWJKYZ")
                .source(RequestSource.NORMAL)
                .status(RequestStatus.ACKNOWLEDGED)
                .build();
        when(supportRequestRepository.findById(1001)).thenReturn(Optional.of(req));

        CreateSupportProfileRequest requestDto = CreateSupportProfileRequest.builder()
                .studentId(201)
                .summary("Tạo mới hồ sơ hỗ trợ")
                .linkRequestId(1001)
                .build();

        CounselorProfileDetailResponse resp = service.createProfile(counselorUser, requestDto);

        assertThat(resp.getProfileId()).isEqualTo(601);
        assertThat(req.getProfile()).isEqualTo(created);
        verify(systemLogService).log(eq(counselorUser), eq("CREATE_SUPPORT_PROFILE"), eq("SupportProfile"), eq(601), eq(LogResult.SUCCESS), any());
    }

    @Test
    void updateSummary_success_updatesSummaryAndLogs() {
        when(counselorRepository.findById(101)).thenReturn(Optional.of(counselor));
        when(supportProfileRepository.findByIdWithDetails(501)).thenReturn(Optional.of(profile));
        when(supportProfileRepository.save(any(SupportProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateSupportProfileSummaryRequest req = UpdateSupportProfileSummaryRequest.builder()
                .summary("Tóm tắt đã được chuyên viên cập nhật sau buổi tham vấn.")
                .build();

        CounselorProfileDetailResponse resp = service.updateSummary(counselorUser, 501, req);

        assertThat(resp.getSummary()).isEqualTo("Tóm tắt đã được chuyên viên cập nhật sau buổi tham vấn.");
        verify(systemLogService).log(eq(counselorUser), eq("UPDATE_PROFILE_SUMMARY"), eq("SupportProfile"), eq(501), eq(LogResult.SUCCESS), any());
    }

    @Test
    void updateStatus_success_closesProfileAndLogs() {
        when(counselorRepository.findById(101)).thenReturn(Optional.of(counselor));
        when(supportProfileRepository.findByIdWithDetails(501)).thenReturn(Optional.of(profile));
        when(supportProfileRepository.save(any(SupportProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateSupportProfileStatusRequest req = UpdateSupportProfileStatusRequest.builder()
                .status(ProfileStatus.CLOSED)
                .summary("Hoàn thành lộ trình tham vấn, sinh viên đã ổn định tâm lý.")
                .build();

        CounselorProfileDetailResponse resp = service.updateStatus(counselorUser, 501, req);

        assertThat(resp.getStatus()).isEqualTo(ProfileStatus.CLOSED);
        assertThat(resp.getSummary()).isEqualTo("Hoàn thành lộ trình tham vấn, sinh viên đã ổn định tâm lý.");
        verify(systemLogService).log(eq(counselorUser), eq("UPDATE_PROFILE_STATUS"), eq("SupportProfile"), eq(501), eq(LogResult.SUCCESS), any());
    }
}
