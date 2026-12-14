package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.sos.*;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CounselorSosServiceImplTest {

    private SupportRequestRepository supportRequestRepository;
    private RequestActionRepository requestActionRepository;
    private SystemLogService systemLogService;
    private CallLogRepository callLogRepository;
    private RequestHandoverRepository requestHandoverRepository;
    private CounselorRepository counselorRepository;
    private CounselorSosServiceImpl service;
    private final User me = User.builder().userId(7).role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
    private final Counselor meCounselor = Counselor.builder().counselorId(7).fullName("ThS. Tâm").build();
    private SupportRequest sos;

    @BeforeEach
    void setUp() {
        supportRequestRepository = mock(SupportRequestRepository.class);
        counselorRepository = mock(CounselorRepository.class);
        callLogRepository = mock(CallLogRepository.class);
        requestHandoverRepository = mock(RequestHandoverRepository.class);
        requestActionRepository = mock(RequestActionRepository.class);
        SystemConfigRepository systemConfigRepository = mock(SystemConfigRepository.class);
        systemLogService = mock(SystemLogService.class);
        service = new CounselorSosServiceImpl(supportRequestRepository, counselorRepository, requestActionRepository,
                systemConfigRepository, systemLogService, callLogRepository, requestHandoverRepository,
                mock(UserRepository.class));
        when(counselorRepository.findById(7)).thenReturn(Optional.of(meCounselor));
        when(systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID))
                .thenReturn(Optional.of(SystemConfig.builder().backupEscalationMinutes(3).build()));

        sos = SupportRequest.builder().requestId(5).requestCode("SOS-1").source(RequestSource.STUDENT_SOS)
                .status(RequestStatus.PENDING)
                .student(Student.builder().studentId(10).studentCode("23520001").fullName("Lê Văn Học").build())
                .build();
        sos.setCreatedAt(LocalDateTime.of(2026, 12, 1, 10, 0));
        when(supportRequestRepository.findByIdForUpdate(5)).thenReturn(Optional.of(sos));
        when(supportRequestRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private void assertError(ErrorCode expected) {
        assertThatThrownBy(() -> service.acknowledge(me, 5)).isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(expected);
        verify(supportRequestRepository, never()).saveAndFlush(any());
        verify(systemLogService, atLeastOnce()).log(eq(me), eq(CounselorSosServiceImpl.LOG_ACTION_ACKNOWLEDGE), any(), eq(5),
                eq(LogResult.DENIED), any());
    }

    @Test
    void acknowledgeLocksEventToCounselor() {
        CounselorSosResponse res = service.acknowledge(me, 5);

        assertThat(sos.getStatus()).isEqualTo(RequestStatus.ACKNOWLEDGED);
        assertThat(sos.getAssignedTo()).isSameAs(meCounselor);
        assertThat(sos.getAcknowledgedAt()).isNotNull();
        assertThat(res.isAssignedToMe()).isTrue();
        assertThat(res.getBackupDueAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 10, 3));
        verify(requestActionRepository).save(any());
        verify(systemLogService).log(eq(me), eq(CounselorSosServiceImpl.LOG_ACTION_ACKNOWLEDGE), any(), eq(5),
                eq(LogResult.SUCCESS), any());
    }

    @Test
    void secondCounselorGetsConflictWithOwnerName() {
        sos.setAssignedTo(Counselor.builder().counselorId(8).fullName("ThS. Bình").build());
        sos.setAcknowledgedAt(LocalDateTime.now());
        sos.setStatus(RequestStatus.ACKNOWLEDGED);

        assertThatThrownBy(() -> service.acknowledge(me, 5)).hasMessageContaining("ThS. Bình");
        assertError(ErrorCode.REQUEST_ALREADY_ACKNOWLEDGED);
    }

    @Test
    void overdueStillAcknowledgeable() {
        sos.setStatus(RequestStatus.OVERDUE);
        service.acknowledge(me, 5);
        assertThat(sos.getStatus()).isEqualTo(RequestStatus.ACKNOWLEDGED);
    }

    @Test
    void closedRejected() {
        sos.setStatus(RequestStatus.CLOSED);
        assertError(ErrorCode.EVENT_ALREADY_CLOSED);
    }

    @Test
    void normalRequestIsNotSos() {
        sos.setSource(RequestSource.NORMAL);
        assertThatThrownBy(() -> service.acknowledge(me, 5)).isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.REQUEST_NOT_FOUND);
    }

    @Test
    void listHidesClosedButKeepsFalseSosUntilClosed() {
        SupportRequest closed = SupportRequest.builder().requestId(6).status(RequestStatus.CLOSED).student(sos.getStudent()).build();
        SupportRequest falseSos = SupportRequest.builder().requestId(7).status(RequestStatus.PENDING).isFalseSos(true).student(sos.getStudent()).build();
        when(supportRequestRepository.findAllActiveBySourcesWithDetails(CounselorSosServiceImpl.EMERGENCY_SOURCES))
                .thenReturn(List.of(sos, closed, falseSos));

        assertThat(service.listActive(me)).extracting(CounselorSosResponse::getRequestId).containsExactly(5, 7);
    }

    @Test
    void queueReportsStudentCallWithoutLoadingHistory() {
        SupportRequest other = SupportRequest.builder().requestId(8).status(RequestStatus.ACKNOWLEDGED).student(sos.getStudent()).build();
        when(supportRequestRepository.findAllActiveBySourcesWithDetails(CounselorSosServiceImpl.EMERGENCY_SOURCES))
                .thenReturn(List.of(sos, other));
        when(callLogRepository.findRequestIdsWithTarget(anyCollection(), eq(CallTarget.STUDENT))).thenReturn(List.of(5));

        assertThat(service.listActive(me))
                .extracting(CounselorSosResponse::getRequestId, CounselorSosResponse::isHasStudentCallLog)
                .containsExactly(tuple(5, true), tuple(8, false));
    }

    // ---------- Thao tác sau khi tiếp nhận ----------

    private void assignToMe() {
        sos.setAssignedTo(meCounselor);
        sos.setAcknowledgedAt(LocalDateTime.now());
        sos.setStatus(RequestStatus.ACKNOWLEDGED);
    }

    private static void assertCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call).isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(expected);
    }

    @Test
    void callLogMovesToInProgressAndRecordsAction() {
        assignToMe();
        service.logStudentCall(me, 5, new SosCallRequest(CallResult.ANSWERED, " ổn "));

        org.mockito.ArgumentCaptor<CallLog> call = org.mockito.ArgumentCaptor.forClass(CallLog.class);
        verify(callLogRepository).save(call.capture());
        assertThat(call.getValue().getTargetType()).isEqualTo(CallTarget.STUDENT);
        assertThat(call.getValue().getNote()).isEqualTo("ổn");
        assertThat(call.getValue().getCalledBy()).isSameAs(meCounselor);
        assertThat(sos.getStatus()).isEqualTo(RequestStatus.IN_PROGRESS);
        verify(requestActionRepository).save(argThat(a -> a.getActionType().equals("CALL_LOGGED")));
    }

    @Test
    void onlyAssigneeCanAct() {
        sos.setAssignedTo(Counselor.builder().counselorId(8).fullName("ThS. Bình").build());
        sos.setStatus(RequestStatus.ACKNOWLEDGED);

        assertCode(() -> service.logStudentCall(me, 5, new SosCallRequest(CallResult.ANSWERED, null)), ErrorCode.SOS_NOT_ASSIGNEE);
        assertCode(() -> service.close(me, 5, new SosCloseRequest("xong")), ErrorCode.SOS_NOT_ASSIGNEE);
        verifyNoInteractions(callLogRepository);
        verify(supportRequestRepository, never()).saveAndFlush(any());
    }

    @Test
    void unacknowledgedCannotBeActedOn() {
        assertCode(() -> service.markFalseSos(me, 5, new SosFalseRequest("x")), ErrorCode.SOS_NOT_ASSIGNEE);
    }

    @Test
    void closeRequiresStudentCall() {
        assignToMe();
        when(callLogRepository.existsByRequestRequestIdAndTargetType(5, CallTarget.STUDENT)).thenReturn(false);

        assertCode(() -> service.close(me, 5, new SosCloseRequest("xong")), ErrorCode.CANNOT_CLOSE_WITHOUT_CALL_LOG);
        assertThat(sos.getStatus()).isEqualTo(RequestStatus.ACKNOWLEDGED);
    }

    @Test
    void closeSetsClosedFieldsAfterRecordingAction() {
        assignToMe();
        when(callLogRepository.existsByRequestRequestIdAndTargetType(5, CallTarget.STUDENT)).thenReturn(true);

        service.close(me, 5, new SosCloseRequest(" Đã ổn định "));

        assertThat(sos.getStatus()).isEqualTo(RequestStatus.CLOSED);
        assertThat(sos.getClosedBy()).isSameAs(meCounselor);
        assertThat(sos.getClosedAt()).isNotNull();
        assertThat(sos.getResolutionNote()).isEqualTo("Đã ổn định");
        // Hành động phải ghi trước khi đóng (trigger trg_not_closed)
        var order = inOrder(requestActionRepository, supportRequestRepository);
        order.verify(requestActionRepository).save(argThat(a -> a.getActionType().equals("CLOSED")));
        order.verify(supportRequestRepository).saveAndFlush(argThat(r -> r.getStatus() == RequestStatus.CLOSED));
    }

    @Test
    void markFalseSosOnce() {
        assignToMe();
        assertCode(() -> service.markFalseSos(me, 5, new SosFalseRequest("chưa gọi")), ErrorCode.INVALID_REQUEST);
        assertThat(sos.getIsFalseSos()).isNotEqualTo(Boolean.TRUE);

        when(callLogRepository.existsByRequestRequestIdAndTargetType(5, CallTarget.STUDENT)).thenReturn(true);
        service.markFalseSos(me, 5, new SosFalseRequest("SV xác nhận bấm nhầm"));
        assertThat(sos.getIsFalseSos()).isTrue();
        assertThat(sos.getFalseSosMarkedBy()).isSameAs(meCounselor);
        assertThat(sos.getFalseSosMarkedAt()).isNotNull();

        assertCode(() -> service.markFalseSos(me, 5, new SosFalseRequest("lần 2")), ErrorCode.SOS_ALREADY_MARKED_FALSE);
    }

    @Test
    void handoverToActiveColleague() {
        assignToMe();
        User otherUser = User.builder().userId(8).role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
        Counselor other = Counselor.builder().counselorId(8).fullName("ThS. Bình").user(otherUser).build();
        when(counselorRepository.findById(8)).thenReturn(Optional.of(other));

        CounselorSosResponse res = service.handover(me, 5, new SosHandoverRequest(8, "Đã gọi, cần theo dõi"));

        verify(requestHandoverRepository).saveAndFlush(argThat(h -> h.getFromCounselor() == meCounselor && h.getToCounselor() == other));
        assertThat(sos.getAssignedTo()).isSameAs(other);
        assertThat(res.isAssignedToMe()).isFalse();
    }

    @Test
    void handoverToSelfOrInactiveRejected() {
        assignToMe();
        assertCode(() -> service.handover(me, 5, new SosHandoverRequest(7, "x")), ErrorCode.HANDOVER_TARGET_INVALID);

        Counselor locked = Counselor.builder().counselorId(9).fullName("Khóa")
                .user(User.builder().userId(9).status(UserStatus.LOCKED).build()).build();
        when(counselorRepository.findById(9)).thenReturn(Optional.of(locked));
        assertCode(() -> service.handover(me, 5, new SosHandoverRequest(9, "x")), ErrorCode.HANDOVER_TARGET_INVALID);
        verifyNoInteractions(requestHandoverRepository);
    }

    @Test
    void needRecontactLifecycle_contactSyncEvents_andBulkTriageMetrics() {
        var alertRepo = mock(EmergencyAlertRepository.class);
        var updateRepo = mock(RequestUpdateRepository.class);
        var publisher = mock(org.springframework.context.ApplicationEventPublisher.class);
        var cfgRepo = mock(SystemConfigRepository.class);
        when(cfgRepo.findById(SystemConfigRepository.CONFIG_ID))
                .thenReturn(Optional.of(SystemConfig.builder().backupEscalationMinutes(3).overdueMinutes(8).build()));

        CounselorSosServiceImpl fullService = new CounselorSosServiceImpl(
                supportRequestRepository, counselorRepository, requestActionRepository, cfgRepo,
                systemLogService, callLogRepository, requestHandoverRepository, mock(UserRepository.class),
                alertRepo, updateRepo, publisher, null);

        // 1. NEED_RECONTACT chưa có assignee vẫn cho phép tiếp nhận và bắn event đồng bộ Contact
        sos.setStatus(RequestStatus.NEED_RECONTACT);
        fullService.acknowledge(me, 5);
        assertThat(sos.getStatus()).isEqualTo(RequestStatus.ACKNOWLEDGED);
        verify(publisher).publishEvent(argThat((Object e) -> e instanceof com.se100.se100backend.event.SosStatusUpdatedEvent ev
                && "ACKNOWLEDGED".equals(ev.getUpdateKind())));

        // 2. Gọi SV NO_ANSWER -> NEED_RECONTACT; gọi lại ANSWERED -> IN_PROGRESS
        fullService.logStudentCall(me, 5, new SosCallRequest(CallResult.NO_ANSWER, "không nghe máy"));
        assertThat(sos.getStatus()).isEqualTo(RequestStatus.NEED_RECONTACT);
        fullService.logStudentCall(me, 5, new SosCallRequest(CallResult.ANSWERED, "đã liên lạc lại"));
        assertThat(sos.getStatus()).isEqualTo(RequestStatus.IN_PROGRESS);

        // 3. Đánh dấu bấm nhầm (đã có cuộc gọi SV) -> bắn event FALSE_SOS trấn an Contact
        when(callLogRepository.existsByRequestRequestIdAndTargetType(5, CallTarget.STUDENT)).thenReturn(true);
        fullService.markFalseSos(me, 5, new SosFalseRequest("Bấm nhầm"));
        verify(publisher).publishEvent(argThat((Object e) -> e instanceof com.se100.se100backend.event.SosStatusUpdatedEvent ev
                && "FALSE_SOS".equals(ev.getUpdateKind())));

        // 4. listQueue tổng hợp bulk alertSummary + hasMisclickNote + myActiveSosCount
        when(supportRequestRepository.findAllActiveBySourcesWithDetails(CounselorSosServiceImpl.EMERGENCY_SOURCES))
                .thenReturn(List.of(sos));
        when(alertRepo.findAlertSummariesByRequestIds(List.of(5))).thenReturn(List.<Object[]>of(
                new Object[]{5, DeliveryStatus.DELIVERED, LocalDateTime.now(), Boolean.TRUE, Boolean.FALSE},
                new Object[]{5, DeliveryStatus.FAILED, null, null, Boolean.FALSE}
        ));
        when(updateRepo.findRequestIdsWithContentLike(eq(List.of(5)), anyString())).thenReturn(List.of(5));

        List<CounselorSosResponse> queue = fullService.listQueue(me, false);
        assertThat(queue).singleElement().satisfies(item -> {
            assertThat(item.isHasMisclickNote()).isTrue();
            assertThat(item.getMyActiveSosCount()).isEqualTo(1);
            assertThat(item.getAlertSummary().total()).isEqualTo(2);
            assertThat(item.getAlertSummary().delivered()).isEqualTo(1);
            assertThat(item.getAlertSummary().failed()).isEqualTo(1);
            assertThat(item.getAlertSummary().canHelp()).isEqualTo(1);
        });
    }

    @Test
    void counselorInitiatedEventAppearsInQueueMarksNoFalseSosAndClosesWithoutCallLog() {
        SupportRequest manual = SupportRequest.builder()
                .requestId(90)
                .requestCode("CB-20261215-TEST01")
                .source(RequestSource.COUNSELOR_INITIATED)
                .status(RequestStatus.ACKNOWLEDGED)
                .description("Cần báo người thân gấp")
                .student(sos.getStudent())
                .assignedTo(meCounselor)
                .acknowledgedAt(LocalDateTime.now())
                .build();

        when(supportRequestRepository.findAllActiveBySourcesWithDetails(CounselorSosServiceImpl.EMERGENCY_SOURCES))
                .thenReturn(List.of(manual));
        when(supportRequestRepository.findActiveByIdAndSourcesWithDetails(90, CounselorSosServiceImpl.EMERGENCY_SOURCES))
                .thenReturn(Optional.of(manual));
        when(supportRequestRepository.findByIdForUpdate(90)).thenReturn(Optional.of(manual));
        when(supportRequestRepository.saveAndFlush(any(SupportRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service.listActive(me)).singleElement().satisfies(item -> {
            assertThat(item.getSource()).isEqualTo(RequestSource.COUNSELOR_INITIATED);
            assertThat(item.getDescription()).isEqualTo("Cần báo người thân gấp");
        });

        CounselorSosResponse detail = service.getDetail(me, 90);
        assertThat(detail.getSource()).isEqualTo(RequestSource.COUNSELOR_INITIATED);
        assertThat(detail.getDescription()).isEqualTo("Cần báo người thân gấp");

        assertCode(() -> service.markFalseSos(me, 90, new SosFalseRequest("không hợp lệ")), ErrorCode.INVALID_REQUEST);

        CounselorSosResponse closed = service.close(me, 90, new SosCloseRequest("Đã phối hợp xong với gia đình"));
        assertThat(closed.getStatus()).isEqualTo(RequestStatus.CLOSED);
        verify(callLogRepository, never()).existsByRequestRequestIdAndTargetType(90, CallTarget.STUDENT);
    }
}
