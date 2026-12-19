package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.rating.CounselorRatingSummaryResponse;
import com.se100.se100backend.dto.rating.RatingItemResponse;
import com.se100.se100backend.dto.rating.SubmitRatingRequest;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.SystemLogService;
import com.se100.se100backend.service.UserAvatarService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CounselorRatingServiceImplTest {

    @Mock private CounselorRatingRepository ratingRepository;
    @Mock private StudentRepository studentRepository;
    @Mock private CounselorRepository counselorRepository;
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private SupportRequestRepository supportRequestRepository;
    @Mock private UserAvatarService userAvatarService;
    @Mock private SystemLogService systemLogService;

    private CounselorRatingServiceImpl service;
    private User studentUser;
    private Student student;
    private Counselor counselor;
    private Counselor substitute;

    @BeforeEach
    void setUp() {
        service = new CounselorRatingServiceImpl(
                ratingRepository, studentRepository, counselorRepository,
                appointmentRepository, supportRequestRepository, userAvatarService, systemLogService
        );
        studentUser = User.builder().userId(101).username("21520001").role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();
        student = Student.builder().studentId(101).studentCode("21520001").fullName("Nguyễn Văn A").user(studentUser).build();
        counselor = Counselor.builder().counselorId(2).fullName("ThS. Minh Tâm").build();
        substitute = Counselor.builder().counselorId(3).fullName("ThS. Hoàng Lan").build();
    }

    @Test
    void submitRating_completedAppointment_creditsSubstituteAndIncludesStudentIdentity() {
        Appointment ap = Appointment.builder()
                .appointmentId(10).student(student).counselor(counselor).substituteCounselor(substitute)
                .status(AppointmentStatus.COMPLETED).build();
        when(studentRepository.findById(101)).thenReturn(Optional.of(student));
        when(appointmentRepository.findById(10)).thenReturn(Optional.of(ap));
        when(ratingRepository.existsByStudentStudentIdAndTargetTypeAndTargetIdAndDeletedAtIsNull(
                101, RatingTargetType.APPOINTMENT, 10)).thenReturn(false);
        when(ratingRepository.saveAndFlush(any(CounselorRating.class))).thenAnswer(inv -> {
            CounselorRating r = inv.getArgument(0);
            r.setRatingId(500);
            return r;
        });
        when(userAvatarService.resolveAvatarUrl(101)).thenReturn("/api/v1/users/101/avatar?v=1");

        RatingItemResponse res = service.submitRating(studentUser, SubmitRatingRequest.builder()
                .targetType(RatingTargetType.APPOINTMENT).targetId(10).stars(5).comment("  Rất tận tâm  ").build());

        assertThat(res.getCounselorId()).isEqualTo(3);
        assertThat(res.getStudentName()).isEqualTo("Nguyễn Văn A");
        assertThat(res.getStudentCode()).isEqualTo("21520001");
        assertThat(res.getComment()).isEqualTo("Rất tận tâm");
        verify(systemLogService).log(eq(studentUser), eq("RATING_SUBMIT"), eq("Counselor_Ratings"), eq(500), eq(LogResult.SUCCESS), anyString());
    }

    @Test
    void submitRating_rejectsIneligibleOrFalseSosOrDuplicate() {
        when(studentRepository.findById(101)).thenReturn(Optional.of(student));

        SupportRequest falseSos = SupportRequest.builder()
                .requestId(20).student(student).source(RequestSource.STUDENT_SOS)
                .status(RequestStatus.CLOSED).assignedTo(counselor).isFalseSos(true).build();
        when(supportRequestRepository.findById(20)).thenReturn(Optional.of(falseSos));
        assertThatThrownBy(() -> service.submitRating(studentUser, SubmitRatingRequest.builder()
                .targetType(RatingTargetType.SOS).targetId(20).stars(4).build()))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.RATING_NOT_ELIGIBLE);

        SupportRequest validReq = SupportRequest.builder()
                .requestId(21).student(student).source(RequestSource.NORMAL)
                .status(RequestStatus.CLOSED).assignedTo(counselor).build();
        when(supportRequestRepository.findById(21)).thenReturn(Optional.of(validReq));
        when(ratingRepository.existsByStudentStudentIdAndTargetTypeAndTargetIdAndDeletedAtIsNull(
                101, RatingTargetType.SUPPORT_REQUEST, 21)).thenReturn(true);
        assertThatThrownBy(() -> service.submitRating(studentUser, SubmitRatingRequest.builder()
                .targetType(RatingTargetType.SUPPORT_REQUEST).targetId(21).stars(5).build()))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.RATING_ALREADY_SUBMITTED);
    }

    @Test
    void getCounselorRatingsForAdmin_computesAverageDistributionAndStudentNameCode() {
        when(counselorRepository.findById(2)).thenReturn(Optional.of(counselor));
        CounselorRating r1 = CounselorRating.builder().ratingId(1).student(student).counselor(counselor)
                .targetType(RatingTargetType.APPOINTMENT).targetId(10).stars(5).comment("Tuyệt vời").build();
        CounselorRating r2 = CounselorRating.builder().ratingId(2).student(student).counselor(counselor)
                .targetType(RatingTargetType.SUPPORT_REQUEST).targetId(20).stars(4).comment("Tốt").build();
        when(ratingRepository.findAllByCounselorIdWithStudent(2)).thenReturn(List.of(r1, r2));
        when(userAvatarService.resolveAvatarUrls(any())).thenReturn(Map.of(101, "/api/v1/users/101/avatar?v=2"));

        CounselorRatingSummaryResponse summary = service.getCounselorRatingsForAdmin(2);
        assertThat(summary.getAverageRating()).isEqualTo(4.5);
        assertThat(summary.getRatingCount()).isEqualTo(2);
        assertThat(summary.getDistribution()).containsEntry(5, 1L).containsEntry(4, 1L).containsEntry(1, 0L);
        assertThat(summary.getItems()).hasSize(2);
        assertThat(summary.getItems().get(0).getStudentName()).isEqualTo("Nguyễn Văn A");
        assertThat(summary.getItems().get(0).getStudentCode()).isEqualTo("21520001");
    }
}
