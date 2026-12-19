package com.se100.se100backend.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.se100.se100backend.dto.appointment.CounselorAppointmentResponse;
import com.se100.se100backend.dto.support.CloseSupportRequestDto;
import com.se100.se100backend.dto.support.CounselorSupportRequestResponse;
import com.se100.se100backend.dto.support.ScheduleFromRequestDto;
import com.se100.se100backend.entity.Appointment;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.CounselorAvailability;
import com.se100.se100backend.entity.RequestAction;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.SupportProfile;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.entity.Survey;
import com.se100.se100backend.entity.SurveyResult;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.IssueGroup;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.SurveyResultStatus;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.event.AppointmentStatusChangedEvent;
import com.se100.se100backend.event.SupportRequestUpdatedEvent;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.AppointmentRepository;
import com.se100.se100backend.repository.CounselorAvailabilityRepository;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.RequestActionRepository;
import com.se100.se100backend.repository.SupportRequestRepository;
import com.se100.se100backend.repository.SurveyResultRepository;
import com.se100.se100backend.service.SystemLogService;
import org.springframework.context.ApplicationEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CounselorSupportRequestServiceImplTest {

    @Mock
    private SupportRequestRepository supportRequestRepository;

    @Mock
    private CounselorRepository counselorRepository;

    @Mock
    private SurveyResultRepository surveyResultRepository;

    @Mock
    private com.se100.se100backend.repository.SupportProfileRepository supportProfileRepository;

    @Mock
    private RequestActionRepository requestActionRepository;

    @Mock
    private CounselorAvailabilityRepository counselorAvailabilityRepository;

    @Mock
    private AppointmentRepository appointmentRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private SystemLogService systemLogService;

    private CounselorSupportRequestServiceImpl service;

    private User counselorUserA;
    private Counselor counselorA;
    private User counselorUserB;
    private Counselor counselorB;
    private Student student1;
    private Student student2;
    private Survey sampleSurvey;

    @BeforeEach
    void setUp() {
        service = new CounselorSupportRequestServiceImpl(
                supportRequestRepository,
                counselorRepository,
                supportProfileRepository,
                surveyResultRepository,
                requestActionRepository,
                counselorAvailabilityRepository,
                appointmentRepository,
                eventPublisher,
                systemLogService,
                new ObjectMapper().findAndRegisterModules()
        );

        counselorUserA = User.builder()
                .userId(10)
                .username("cv.tam")
                .role(UserRole.COUNSELOR)
                .status(UserStatus.ACTIVE)
                .build();
        counselorA = Counselor.builder()
                .counselorId(10)
                .user(counselorUserA)
                .fullName("ThS. Nguyễn Văn Tâm")
                .specialization("Tâm lý học đường")
                .build();

        counselorUserB = User.builder()
                .userId(11)
                .username("cv.lan")
                .role(UserRole.COUNSELOR)
                .status(UserStatus.ACTIVE)
                .build();
        counselorB = Counselor.builder()
                .counselorId(11)
                .user(counselorUserB)
                .fullName("ThS. Trần Thị Lan")
                .specialization("Tham vấn cá nhân")
                .build();

        student1 = Student.builder()
                .studentId(101)
                .studentCode("22520001")
                .fullName("Phạm Minh Đạt")
                .faculty("Công nghệ Phần mềm")
                .major("Kỹ thuật Phần mềm")
                .phoneNumber("0901112222")
                .isPhoneVerified(true)
                .email("22520001@gm.uit.edu.vn")
                .build();

        student2 = Student.builder()
                .studentId(102)
                .studentCode("22520002")
                .fullName("Lê Hoàng Anh")
                .faculty("Hệ thống Thông tin")
                .phoneNumber("0903334444")
                .isPhoneVerified(false)
                .email("22520002@gm.uit.edu.vn")
                .build();

        sampleSurvey = Survey.builder()
                .surveyId(1)
                .title("Khảo sát sàng lọc căng thẳng")
                .version("v1.0")
                .scoringRules("""
                        {
                          "maxScore": 15,
                          "thresholds": [
                            {"minScore": 0, "maxScore": 4, "level": "Bình thường", "description": "Ổn định"},
                            {"minScore": 5, "maxScore": 9, "level": "Căng thẳng nhẹ", "description": "Theo dõi"},
                            {"minScore": 10, "maxScore": 15, "level": "Cần chú ý", "description": "Nên trao đổi chuyên viên"}
                          ]
                        }
                        """)
                .build();
    }

    @Test
    void listSupportRequests_filtersByStatusIssueGroupScopeAndVietnameseKeyword() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselorA));

        SupportRequest reqPending1 = SupportRequest.builder()
                .requestId(1)
                .requestCode("YC-20261121-AAA111")
                .student(student1)
                .source(RequestSource.NORMAL)
                .status(RequestStatus.PENDING)
                .issueGroup(IssueGroup.ACADEMIC)
                .description("Em gặp áp lực học kỳ cuối")
                .contactPhone("0901112222")
                .build();
        reqPending1.setCreatedAt(LocalDateTime.now().minusHours(2));

        SupportRequest reqMine = SupportRequest.builder()
                .requestId(2)
                .requestCode("YC-20261121-BBB222")
                .student(student2)
                .assignedTo(counselorA)
                .source(RequestSource.NORMAL)
                .status(RequestStatus.ACKNOWLEDGED)
                .acknowledgedAt(LocalDateTime.now().minusMinutes(30))
                .issueGroup(IssueGroup.FINANCIAL)
                .description("Khó khăn học phí")
                .build();
        reqMine.setCreatedAt(LocalDateTime.now().minusHours(3));

        SupportRequest reqOther = SupportRequest.builder()
                .requestId(3)
                .requestCode("YC-20261121-CCC333")
                .student(student2)
                .assignedTo(counselorB)
                .source(RequestSource.NORMAL)
                .status(RequestStatus.ACKNOWLEDGED)
                .acknowledgedAt(LocalDateTime.now().minusHours(1))
                .issueGroup(IssueGroup.ACADEMIC)
                .description("Hỗ trợ khác")
                .build();

        when(supportRequestRepository.findAllActiveBySourceWithDetails(RequestSource.NORMAL))
                .thenReturn(List.of(reqPending1, reqMine, reqOther));

        SurveyResult newerSurvey = SurveyResult.builder()
                .resultId(51)
                .student(student1)
                .survey(sampleSurvey)
                .score(11.0)
                .status(SurveyResultStatus.COMPLETE)
                .build();
        newerSurvey.setCreatedAt(LocalDateTime.now().minusHours(1));

        SurveyResult olderSurvey = SurveyResult.builder()
                .resultId(50)
                .student(student1)
                .survey(sampleSurvey)
                .score(3.0)
                .status(SurveyResultStatus.COMPLETE)
                .build();
        olderSurvey.setCreatedAt(LocalDateTime.now().minusDays(2));

        when(surveyResultRepository.findAllActiveByStudentIdsWithSurveyOrderByCreatedAtDesc(any(Collection.class)))
                .thenReturn(List.of(newerSurvey, olderSurvey));

        // 1. unassigned + PENDING + ACADEMIC + accent-folded Vietnamese keyword ("pham minh dat")
        List<CounselorSupportRequestResponse> unassigned = service.listSupportRequests(
                counselorUserA, RequestStatus.PENDING, IssueGroup.ACADEMIC, "unassigned", "pham minh dat");

        assertThat(unassigned).hasSize(1);
        CounselorSupportRequestResponse dto = unassigned.get(0);
        assertThat(dto.getRequestCode()).isEqualTo("YC-20261121-AAA111");
        assertThat(dto.getAssignedTo()).isNull();
        assertThat(dto.getLatestSurvey()).isNotNull();
        assertThat(dto.getLatestSurvey().getResultId()).isEqualTo(51);
        assertThat(dto.getLatestSurvey().getScore()).isEqualTo(11.0);
        assertThat(dto.getLatestSurvey().getMaxScore()).isEqualTo(15);
        assertThat(dto.getLatestSurvey().getBandLabel()).isEqualTo("Cần chú ý");

        // 2. mine scope
        when(surveyResultRepository.findAllActiveByStudentIdsWithSurveyOrderByCreatedAtDesc(any(Collection.class)))
                .thenReturn(List.of());
        List<CounselorSupportRequestResponse> mine = service.listSupportRequests(
                counselorUserA, null, null, "mine", null);
        assertThat(mine).extracting(CounselorSupportRequestResponse::getRequestId).containsExactly(2);

        // 3. all scope with no filters
        List<CounselorSupportRequestResponse> all = service.listSupportRequests(
                counselorUserA, null, null, null, null);
        assertThat(all).hasSize(3);
    }

    @Test
    void listSupportRequests_invalidAssignedScope_throwsInvalidRequest() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselorA));

        assertThatThrownBy(() -> service.listSupportRequests(counselorUserA, null, null, "others", null))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_REQUEST);
    }

    @Test
    void listSupportRequests_counselorNotFound_throwsCounselorNotFound() {
        when(counselorRepository.findById(10)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.listSupportRequests(counselorUserA, null, null, "all", null))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.COUNSELOR_NOT_FOUND);
    }

    @Test
    void getSupportRequestDetail_success_includesLatestSurvey() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselorA));

        SupportRequest req = SupportRequest.builder()
                .requestId(5)
                .requestCode("YC-20261121-XYZ789")
                .student(student1)
                .source(RequestSource.NORMAL)
                .status(RequestStatus.PENDING)
                .issueGroup(IssueGroup.RELATIONSHIP)
                .description("Khó hòa nhập với bạn cùng phòng")
                .contactPhone("0901112222")
                .build();

        when(supportRequestRepository.findActiveByIdAndSourceWithDetails(5, RequestSource.NORMAL))
                .thenReturn(Optional.of(req));

        SurveyResult surveyResult = SurveyResult.builder()
                .resultId(77)
                .student(student1)
                .survey(sampleSurvey)
                .score(7.0)
                .status(SurveyResultStatus.COMPLETE)
                .build();
        when(surveyResultRepository.findFirstByStudent_StudentIdAndDeletedAtIsNullOrderByCreatedAtDesc(101))
                .thenReturn(Optional.of(surveyResult));

        CounselorSupportRequestResponse detail = service.getSupportRequestDetail(counselorUserA, 5);

        assertThat(detail.getRequestId()).isEqualTo(5);
        assertThat(detail.getStudent().getStudentCode()).isEqualTo("22520001");
        assertThat(detail.getLatestSurvey()).isNotNull();
        assertThat(detail.getLatestSurvey().getBandLabel()).isEqualTo("Căng thẳng nhẹ");
    }

    @Test
    void getSupportRequestDetail_notFound_throwsRequestNotFound() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselorA));
        when(supportRequestRepository.findActiveByIdAndSourceWithDetails(999, RequestSource.NORMAL))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getSupportRequestDetail(counselorUserA, 999))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.REQUEST_NOT_FOUND);
    }

    @Test
    void acknowledgeRequest_success_updatesStatusAssigneeTimestampActionAndAuditLog() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselorA));

        SupportRequest pending = SupportRequest.builder()
                .requestId(12)
                .requestCode("YC-20261121-CLAIM1")
                .student(student1)
                .source(RequestSource.NORMAL)
                .status(RequestStatus.PENDING)
                .severityLevel(null)
                .issueGroup(IssueGroup.ACADEMIC)
                .description("Em cần hỗ trợ định hướng học tập")
                .contactPhone("0901112222")
                .build();

        when(supportRequestRepository.findByIdForUpdate(12)).thenReturn(Optional.of(pending));
        when(supportRequestRepository.saveAndFlush(any(SupportRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(surveyResultRepository.findFirstByStudent_StudentIdAndDeletedAtIsNullOrderByCreatedAtDesc(101))
                .thenReturn(Optional.empty());

        CounselorSupportRequestResponse response = service.acknowledgeRequest(counselorUserA, 12);

        assertThat(response.getStatus()).isEqualTo(RequestStatus.ACKNOWLEDGED);
        assertThat(response.getStatusNote()).isEqualTo("Chuyên viên đã tiếp nhận yêu cầu");
        assertThat(response.getSeverityLevel()).isNull();
        assertThat(response.getAcknowledgedAt()).isNotNull();
        assertThat(response.getAssignedTo()).isNotNull();
        assertThat(response.getAssignedTo().getCounselorId()).isEqualTo(10);
        assertThat(response.getAssignedTo().getFullName()).isEqualTo("ThS. Nguyễn Văn Tâm");

        ArgumentCaptor<RequestAction> actionCaptor = ArgumentCaptor.forClass(RequestAction.class);
        verify(requestActionRepository).save(actionCaptor.capture());
        assertThat(actionCaptor.getValue().getActionType()).isEqualTo("ACKNOWLEDGED");
        assertThat(actionCaptor.getValue().getPerformedBy().getCounselorId()).isEqualTo(10);

        verify(systemLogService).log(
                eq(counselorUserA),
                eq("ACKNOWLEDGE_SUPPORT_REQUEST"),
                eq("SupportRequest"),
                eq(12),
                eq(LogResult.SUCCESS),
                any(String.class)
        );
    }

    @Test
    void acknowledgeRequest_linksStudentsActiveProfileOnlyWhenOwnedByAcknowledger() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselorA));
        when(supportRequestRepository.saveAndFlush(any(SupportRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(surveyResultRepository.findFirstByStudent_StudentIdAndDeletedAtIsNullOrderByCreatedAtDesc(101))
                .thenReturn(Optional.empty());

        com.se100.se100backend.entity.SupportProfile own = com.se100.se100backend.entity.SupportProfile.builder()
                .profileId(70).student(student1).assignedCounselor(counselorA).build();
        SupportRequest first = SupportRequest.builder().requestId(31).requestCode("YC-1").student(student1)
                .source(RequestSource.NORMAL).status(RequestStatus.PENDING).build();
        when(supportRequestRepository.findByIdForUpdate(31)).thenReturn(Optional.of(first));
        when(supportProfileRepository.findFirstActiveByStudentId(101)).thenReturn(Optional.of(own));

        assertThat(service.acknowledgeRequest(counselorUserA, 31).getProfileId()).isEqualTo(70);

        com.se100.se100backend.entity.SupportProfile others = com.se100.se100backend.entity.SupportProfile.builder()
                .profileId(71).student(student1).assignedCounselor(counselorB).build();
        SupportRequest second = SupportRequest.builder().requestId(32).requestCode("YC-2").student(student1)
                .source(RequestSource.NORMAL).status(RequestStatus.PENDING).build();
        when(supportRequestRepository.findByIdForUpdate(32)).thenReturn(Optional.of(second));
        when(supportProfileRepository.findFirstActiveByStudentId(101)).thenReturn(Optional.of(others));

        assertThat(service.acknowledgeRequest(counselorUserA, 32).getProfileId()).isNull();
    }

    @Test
    void acknowledgeRequest_alreadyClaimedByAnotherCounselor_throwsConflict409AndLogsDenied() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselorA));

        SupportRequest claimed = SupportRequest.builder()
                .requestId(20)
                .requestCode("YC-20261121-CLAIM2")
                .student(student1)
                .source(RequestSource.NORMAL)
                .status(RequestStatus.ACKNOWLEDGED)
                .assignedTo(counselorB)
                .acknowledgedAt(LocalDateTime.now().minusMinutes(5))
                .build();

        when(supportRequestRepository.findByIdForUpdate(20)).thenReturn(Optional.of(claimed));

        assertThatThrownBy(() -> service.acknowledgeRequest(counselorUserA, 20))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appEx = (AppException) ex;
                    assertThat(appEx.getErrorCode()).isEqualTo(ErrorCode.REQUEST_ALREADY_ACKNOWLEDGED);
                    assertThat(appEx.getMessage()).contains("ThS. Trần Thị Lan");
                });

        verify(supportRequestRepository, never()).saveAndFlush(any());
        verify(requestActionRepository, never()).save(any());
        verify(systemLogService).log(
                eq(counselorUserA),
                eq("ACKNOWLEDGE_SUPPORT_REQUEST"),
                eq("SupportRequest"),
                eq(20),
                eq(LogResult.DENIED),
                any(String.class)
        );
    }

    @Test
    void acknowledgeRequest_alreadyClaimedBySelf_throwsConflict409WithSelfMessage() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselorA));

        SupportRequest claimedByMe = SupportRequest.builder()
                .requestId(21)
                .requestCode("YC-20261121-SELF01")
                .student(student1)
                .source(RequestSource.NORMAL)
                .status(RequestStatus.ACKNOWLEDGED)
                .assignedTo(counselorA)
                .acknowledgedAt(LocalDateTime.now().minusMinutes(2))
                .build();

        when(supportRequestRepository.findByIdForUpdate(21)).thenReturn(Optional.of(claimedByMe));

        assertThatThrownBy(() -> service.acknowledgeRequest(counselorUserA, 21))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appEx = (AppException) ex;
                    assertThat(appEx.getErrorCode()).isEqualTo(ErrorCode.REQUEST_ALREADY_ACKNOWLEDGED);
                    assertThat(appEx.getMessage()).isEqualTo("Bạn đã tiếp nhận yêu cầu hỗ trợ này trước đó");
                });

        verify(supportRequestRepository, never()).saveAndFlush(any());
        verify(requestActionRepository, never()).save(any());
    }

    @Test
    void acknowledgeRequest_closedRequest_throwsEventAlreadyClosed() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselorA));

        SupportRequest closed = SupportRequest.builder()
                .requestId(22)
                .requestCode("YC-20261121-CLOSE1")
                .student(student1)
                .source(RequestSource.NORMAL)
                .status(RequestStatus.CLOSED)
                .build();

        when(supportRequestRepository.findByIdForUpdate(22)).thenReturn(Optional.of(closed));

        assertThatThrownBy(() -> service.acknowledgeRequest(counselorUserA, 22))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.EVENT_ALREADY_CLOSED);

        verify(supportRequestRepository, never()).saveAndFlush(any());
    }

    @Test
    void acknowledgeRequest_nonPendingStatusWithoutAssignee_throwsInvalidStatus() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselorA));

        SupportRequest overdue = SupportRequest.builder()
                .requestId(23)
                .requestCode("YC-20261121-OVER01")
                .student(student1)
                .source(RequestSource.NORMAL)
                .status(RequestStatus.OVERDUE)
                .build();

        when(supportRequestRepository.findByIdForUpdate(23)).thenReturn(Optional.of(overdue));

        assertThatThrownBy(() -> service.acknowledgeRequest(counselorUserA, 23))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.REQUEST_STATUS_INVALID_FOR_ACKNOWLEDGE);

        verify(supportRequestRepository, never()).saveAndFlush(any());
    }

    @Test
    void acknowledgeRequest_sosSourceRejectedAsNotFound() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselorA));

        SupportRequest sos = SupportRequest.builder()
                .requestId(24)
                .requestCode("SOS-20261121-SOS999")
                .student(student1)
                .source(RequestSource.STUDENT_SOS)
                .status(RequestStatus.PENDING)
                .build();

        when(supportRequestRepository.findByIdForUpdate(24)).thenReturn(Optional.of(sos));

        assertThatThrownBy(() -> service.acknowledgeRequest(counselorUserA, 24))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.REQUEST_NOT_FOUND);

        verify(supportRequestRepository, never()).saveAndFlush(any());
    }

    @Test
    void closeRequest_success_publishesClosedEvent_andRejectsNonAssignee() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselorA));
        SupportRequest req = SupportRequest.builder()
                .requestId(50).requestCode("YC-CLOSE-50").student(student1)
                .source(RequestSource.NORMAL).status(RequestStatus.ACKNOWLEDGED).assignedTo(counselorA).build();
        when(supportRequestRepository.findByIdForUpdate(50)).thenReturn(Optional.of(req));
        when(supportRequestRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        when(surveyResultRepository.findFirstByStudent_StudentIdAndDeletedAtIsNullOrderByCreatedAtDesc(101))
                .thenReturn(Optional.empty());

        CounselorSupportRequestResponse res = service.closeRequest(
                counselorUserA, 50, CloseSupportRequestDto.builder().resolutionNote("Đã tư vấn qua điện thoại").build());
        assertThat(res.getStatus()).isEqualTo(RequestStatus.CLOSED);
        assertThat(res.getResolutionNote()).isEqualTo("Đã tư vấn qua điện thoại");
        verify(eventPublisher).publishEvent(any(SupportRequestUpdatedEvent.class));

        SupportRequest otherReq = SupportRequest.builder()
                .requestId(51).requestCode("YC-51").student(student1)
                .source(RequestSource.NORMAL).status(RequestStatus.ACKNOWLEDGED).assignedTo(counselorB).build();
        when(supportRequestRepository.findByIdForUpdate(51)).thenReturn(Optional.of(otherReq));
        assertThatThrownBy(() -> service.closeRequest(
                counselorUserA, 51, CloseSupportRequestDto.builder().resolutionNote("Ghi chú").build()))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.SOS_NOT_ASSIGNEE);
    }

    @Test
    void scheduleFromRequest_insertsPendingThenConfirmed_closesRequest_andPublishesEvent() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselorA));
        SupportRequest req = SupportRequest.builder()
                .requestId(60).requestCode("YC-SCHED-60").student(student1)
                .source(RequestSource.NORMAL).status(RequestStatus.ACKNOWLEDGED).assignedTo(counselorA).build();
        LocalDateTime start = LocalDateTime.now().plusDays(2);
        CounselorAvailability slot = CounselorAvailability.builder()
                .availabilityId(88).counselor(counselorA).startTime(start).endTime(start.plusMinutes(50))
                .location("Phòng A1.201").build();
        when(supportRequestRepository.findByIdForUpdate(60)).thenReturn(Optional.of(req));
        when(counselorAvailabilityRepository.findById(88)).thenReturn(Optional.of(slot));
        when(counselorAvailabilityRepository.findBookedIds(List.of(88))).thenReturn(List.of());
        when(appointmentRepository.existsStudentOverlap(eq(101), any(), any(), any())).thenReturn(false);
        when(supportProfileRepository.findFirstActiveByStudentId(101)).thenReturn(Optional.empty());
        when(supportProfileRepository.saveAndFlush(any())).thenAnswer(inv -> {
            SupportProfile p = inv.getArgument(0);
            p.setProfileId(401);
            return p;
        });
        List<AppointmentStatus> savedStatuses = new java.util.ArrayList<>();
        when(appointmentRepository.saveAndFlush(any(Appointment.class))).thenAnswer(inv -> {
            Appointment a = inv.getArgument(0);
            savedStatuses.add(a.getStatus());
            if (a.getAppointmentId() == null) a.setAppointmentId(701);
            return a;
        });
        when(supportRequestRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        CounselorAppointmentResponse ap = service.scheduleFromRequest(
                counselorUserA, 60, ScheduleFromRequestDto.builder().availabilityId(88).note("Mang sổ tay").build());
        assertThat(savedStatuses).containsExactly(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED);
        assertThat(ap.getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        assertThat(req.getStatus()).isEqualTo(RequestStatus.CLOSED);
        assertThat(req.getResolutionNote()).contains("Đã đặt lịch hẹn tham vấn lúc").contains("Mang sổ tay");
        assertThat(req.getProfile().getProfileId()).isEqualTo(401);
        verify(eventPublisher).publishEvent(any(AppointmentStatusChangedEvent.class));
    }
}
