package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.supportprofile.StudentActiveSupportProfileResponse;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.ProfileStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.CounselingSessionRepository;
import com.se100.se100backend.repository.SessionNoteVersionRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.SupportProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentSupportProfileServiceImplTest {

    @Mock
    private StudentRepository studentRepository;
    @Mock
    private SupportProfileRepository supportProfileRepository;
    @Mock
    private CounselingSessionRepository counselingSessionRepository;
    @Mock
    private SessionNoteVersionRepository sessionNoteVersionRepository;

    private StudentSupportProfileServiceImpl service;
    private User studentUser;
    private Student student;
    private Counselor counselor;
    private SupportProfile profile;

    @BeforeEach
    void setUp() {
        service = new StudentSupportProfileServiceImpl(
                studentRepository,
                supportProfileRepository,
                counselingSessionRepository,
                sessionNoteVersionRepository
        );

        studentUser = User.builder()
                .userId(201)
                .username("21522648")
                .role(UserRole.STUDENT)
                .status(UserStatus.ACTIVE)
                .build();

        student = Student.builder()
                .studentId(201)
                .studentCode("21522648")
                .fullName("Trương Tiến")
                .build();

        counselor = Counselor.builder()
                .counselorId(101)
                .fullName("ThS. Trần Thị Mai")
                .build();

        profile = SupportProfile.builder()
                .profileId(501)
                .student(student)
                .assignedCounselor(counselor)
                .receivedDate(LocalDate.of(2026, 10, 15))
                .status(ProfileStatus.IN_PROGRESS)
                .summary("Ghi nhận căng thẳng học tập.")
                .build();
    }

    @Test
    void getActiveProfile_studentNotFound_throwsException() {
        when(studentRepository.findById(201)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getActiveProfile(studentUser))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.STUDENT_NOT_FOUND);
    }

    @Test
    void getActiveProfile_noActiveProfile_returnsEmpty() {
        when(studentRepository.findById(201)).thenReturn(Optional.of(student));
        when(supportProfileRepository.findFirstActiveByStudentId(201)).thenReturn(Optional.empty());

        StudentActiveSupportProfileResponse resp = service.getActiveProfile(studentUser);

        assertThat(resp.isHasActiveProfile()).isFalse();
        assertThat(resp.getGuidances()).isEmpty();
    }

    @Test
    void getActiveProfile_hasActiveProfileWithGuidances_returnsMappedGuidances() {
        when(studentRepository.findById(201)).thenReturn(Optional.of(student));
        when(supportProfileRepository.findFirstActiveByStudentId(201)).thenReturn(Optional.of(profile));

        CounselingSession session = CounselingSession.builder()
                .sessionId(301)
                .sessionTime(LocalDateTime.of(2026, 10, 18, 14, 0))
                .student(student)
                .profile(profile)
                .build();
        when(counselingSessionRepository.findAllActiveByStudentId(201)).thenReturn(List.of(session));

        SessionNoteVersion note = SessionNoteVersion.builder()
                .versionId(401)
                .session(session)
                .version(1)
                .sharedInstructions("Thực hiện bài tập thở 4-7-8 trước khi ngủ.")
                .nextAppointmentDate(LocalDateTime.of(2026, 10, 25, 9, 30))
                .build();
        when(sessionNoteVersionRepository.findAllBySessionIdsWithDetails(List.of(301))).thenReturn(List.of(note));

        StudentActiveSupportProfileResponse resp = service.getActiveProfile(studentUser);

        assertThat(resp.isHasActiveProfile()).isTrue();
        assertThat(resp.getCounselorName()).isEqualTo("ThS. Trần Thị Mai");
        assertThat(resp.getAssignedDate()).isEqualTo("15/10/2026");
        assertThat(resp.getStatus()).isEqualTo("Đang hỗ trợ");
        assertThat(resp.getGuidances()).hasSize(1);
        assertThat(resp.getGuidances().get(0).getAdviceText()).isEqualTo("Thực hiện bài tập thở 4-7-8 trước khi ngủ.");
        assertThat(resp.getGuidances().get(0).getNextAppointmentInfo()).isEqualTo("25/10/2026 09:30");
    }
}
