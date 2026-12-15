package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.contact.ContactAlertDetailResponse;
import com.se100.se100backend.dto.contact.ContactAlertsListResponse;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.event.ContactAlertRespondedEvent;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.EmergencyAlertRepository;
import com.se100.se100backend.repository.EmergencyContactRepository;
import com.se100.se100backend.service.SharingPermissionService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ContactAlertServiceImplTest {

    @Mock
    private EmergencyAlertRepository emergencyAlertRepository;
    @Mock
    private EmergencyContactRepository emergencyContactRepository;
    @Mock
    private SharingPermissionService sharingPermissionService;
    @Mock
    private SystemLogService systemLogService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private com.se100.se100backend.repository.DutyShiftRepository dutyShiftRepository;
    @Mock
    private com.se100.se100backend.repository.SystemConfigRepository systemConfigRepository;

    @InjectMocks
    private ContactAlertServiceImpl service;

    private User contactUser;
    private User otherContactUser;
    private Student student;
    private SupportRequest openSosRequest;
    private EmergencyContact contact;
    private EmergencyAlert alert;

    @BeforeEach
    void setUp() {
        User studentUser = User.builder().userId(1).username("sv01").role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();
        student = Student.builder().studentId(1).user(studentUser).fullName("Nguyễn Văn A").studentCode("24520001").build();
        contactUser = User.builder().userId(21).username("0901111111").role(UserRole.CONTACT).status(UserStatus.ACTIVE).build();
        otherContactUser = User.builder().userId(22).username("0902222222").role(UserRole.CONTACT).status(UserStatus.ACTIVE).build();

        openSosRequest = SupportRequest.builder()
                .requestId(100)
                .requestCode("SOS-20261127-AAA111")
                .student(student)
                .createdBy(studentUser)
                .source(RequestSource.STUDENT_SOS)
                .status(RequestStatus.PENDING)
                .latitude(10.87)
                .longitude(106.80)
                .triggeredAt(LocalDateTime.now().minusMinutes(12))
                .build();

        contact = EmergencyContact.builder()
                .contactId(11)
                .student(student)
                .user(contactUser)
                .priority(1)
                .fullName("Mẹ")
                .phoneNumber("0901111111")
                .isVerified(true)
                .alertPermission(true)
                .build();

        alert = EmergencyAlert.builder()
                .alertId(501)
                .request(openSosRequest)
                .contact(contact)
                .recipientType(RecipientType.CONTACT)
                .sharingBasis(SharingBasis.CONSENT)
                .deliveryStatus(DeliveryStatus.DELIVERED)
                .sentAt(LocalDateTime.now().minusMinutes(11))
                .createdBy(studentUser)
                .build();
    }

    @Test
    void getAlerts_computesNoResponseUsingDynamicConfigAtReadTime() {
        when(emergencyContactRepository.findActiveByUserId(21)).thenReturn(List.of(contact));
        when(emergencyAlertRepository.findAllByContactUserIdWithDetails(21, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(alert)));
        when(systemConfigRepository.findById(com.se100.se100backend.repository.SystemConfigRepository.CONFIG_ID))
                .thenReturn(Optional.of(SystemConfig.builder().contactResponseDeadlineMinutes(10).build()));

        ContactAlertsListResponse response = service.getAlerts(contactUser, 0, 20);

        assertEquals(1, response.getActiveAlerts().size());
        assertTrue(response.getActiveAlerts().get(0).isNoResponse());
        assertEquals("Chưa phản hồi", response.getActiveAlerts().get(0).getStatusText());

        when(systemConfigRepository.findById(com.se100.se100backend.repository.SystemConfigRepository.CONFIG_ID))
                .thenReturn(Optional.of(SystemConfig.builder().contactResponseDeadlineMinutes(20).build()));
        ContactAlertsListResponse longer = service.getAlerts(contactUser, 0, 20);
        assertFalse(longer.getActiveAlerts().get(0).isNoResponse());
        assertEquals("Đang chờ phản hồi", longer.getActiveAlerts().get(0).getStatusText());
    }

    @Test
    void getAlertDetail_otherUser_throwsUnauthorized() {
        when(emergencyAlertRepository.findByIdWithDetails(501)).thenReturn(Optional.of(alert));

        AppException ex = assertThrows(AppException.class, () -> service.getAlertDetail(otherContactUser, 501));
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode());
    }

    @Test
    void getAlertDetail_firstOpen_isReadOnlyAndReturnsLocationWhenAllowed() {
        when(emergencyAlertRepository.findByIdWithDetails(501)).thenReturn(Optional.of(alert));
        when(sharingPermissionService.canReceiveAlerts(contact)).thenReturn(true);

        ContactAlertDetailResponse detail = service.getAlertDetail(contactUser, 501);

        assertNull(alert.getRecipientAck());
        assertEquals(10.87, detail.getLatitude());
        assertEquals(106.80, detail.getLongitude());
        verify(emergencyAlertRepository, never()).save(any());
    }

    @Test
    void getAlertDetail_permissionRevoked_hidesLocation() {
        alert.setDeliveryStatus(DeliveryStatus.CANCELLED);
        when(emergencyAlertRepository.findByIdWithDetails(501)).thenReturn(Optional.of(alert));
        when(sharingPermissionService.canReceiveAlerts(contact)).thenReturn(false);

        ContactAlertDetailResponse detail = service.getAlertDetail(contactUser, 501);

        assertNull(detail.getLatitude());
        assertNull(detail.getLongitude());
    }

    @Test
    void respond_acknowledged_setsAckOnlyWithoutCanHelpOrStudentPush() {
        when(emergencyAlertRepository.findByIdWithDetails(501)).thenReturn(Optional.of(alert));
        when(emergencyAlertRepository.saveAndFlush(any())).thenReturn(alert);
        when(sharingPermissionService.canReceiveAlerts(contact)).thenReturn(true);

        ContactAlertDetailResponse detail = service.respond(contactUser, 501, ContactAlertResponseAction.ACKNOWLEDGED);

        assertNotNull(detail.getRecipientAck());
        assertNull(detail.getCanHelp());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void respond_canHelp_setsCanHelpAndPublishesStudentEvent() {
        when(emergencyAlertRepository.findByIdWithDetails(501)).thenReturn(Optional.of(alert));
        when(emergencyAlertRepository.saveAndFlush(any())).thenReturn(alert);
        when(sharingPermissionService.canReceiveAlerts(contact)).thenReturn(true);

        ContactAlertDetailResponse detail = service.respond(contactUser, 501, ContactAlertResponseAction.CAN_HELP);

        assertTrue(detail.getCanHelp());
        assertNotNull(detail.getRecipientAck());
        verify(eventPublisher).publishEvent(any(ContactAlertRespondedEvent.class));
    }

    @Test
    void respond_closedOrCancelled_throwsEventAlreadyClosed() {
        openSosRequest.setStatus(RequestStatus.CLOSED);
        when(emergencyAlertRepository.findByIdWithDetails(501)).thenReturn(Optional.of(alert));

        AppException ex = assertThrows(AppException.class,
                () -> service.respond(contactUser, 501, ContactAlertResponseAction.CAN_HELP));
        assertEquals(ErrorCode.EVENT_ALREADY_CLOSED, ex.getErrorCode());
    }

    @Test
    void getAlertDetail_fourTierPhoneRouting_andFalseSosStatusText() {
        when(emergencyAlertRepository.findByIdWithDetails(501)).thenReturn(Optional.of(alert));
        when(sharingPermissionService.canReceiveAlerts(contact)).thenReturn(true);

        // Tier 1: Đã có chuyên viên tiếp nhận + có số nội bộ
        Counselor assigned = Counselor.builder().counselorId(7).fullName("ThS. Nguyễn Thị Tâm")
                .internalPhone("0281111111").build();
        openSosRequest.setAssignedTo(assigned);
        ContactAlertDetailResponse t1 = service.getAlertDetail(contactUser, 501);
        assertEquals("0281111111", t1.getCounselorPhone());
        assertEquals("ASSIGNED_COUNSELOR", t1.getPhoneSource());
        assertTrue(t1.isCounselorAssigned());
        assertEquals("ThS. Nguyễn Thị Tâm", t1.getCounselorInCharge());

        // Tier 2 (T1 < T2): Chưa có ai tiếp nhận -> dùng số người trực chính của ca trực hiện hành
        openSosRequest.setAssignedTo(null);
        Counselor onDutyPrimary = Counselor.builder().counselorId(8).fullName("ThS. Trần Trực")
                .internalPhone("0282222222").build();
        DutyShift shift = DutyShift.builder().shiftId(1).primaryCounselor(onDutyPrimary)
                .startTime(LocalDateTime.now().minusHours(1)).endTime(LocalDateTime.now().plusHours(2)).build();
        when(dutyShiftRepository.findCovering(any())).thenReturn(List.of(shift));
        ContactAlertDetailResponse t2 = service.getAlertDetail(contactUser, 501);
        assertEquals("0282222222", t2.getCounselorPhone());
        assertEquals("ON_DUTY_PRIMARY", t2.getPhoneSource());
        assertFalse(t2.isCounselorAssigned());
        assertTrue(t2.getCounselorInCharge().contains("trực ca"));

        // Tier 3: Không có ca trực -> dùng đường dây nóng trường trong System_Config
        when(dutyShiftRepository.findCovering(any())).thenReturn(List.of());
        when(systemConfigRepository.findById(com.se100.se100backend.repository.SystemConfigRepository.CONFIG_ID))
                .thenReturn(Optional.of(SystemConfig.builder().emergencyPhone("0283725200").build()));
        ContactAlertDetailResponse t3 = service.getAlertDetail(contactUser, 501);
        assertEquals("0283725200", t3.getCounselorPhone());
        assertEquals("SCHOOL_HOTLINE", t3.getPhoneSource());

        // Tier 4 & False SOS: không có số trường -> fallback 115, cờ falseSos hiển thị đính chính
        when(systemConfigRepository.findById(com.se100.se100backend.repository.SystemConfigRepository.CONFIG_ID))
                .thenReturn(Optional.empty());
        openSosRequest.setIsFalseSos(true);
        openSosRequest.setStatus(RequestStatus.CLOSED);
        ContactAlertDetailResponse t4 = service.getAlertDetail(contactUser, 501);
        assertNull(t4.getCounselorPhone());
        assertEquals("EMERGENCY_FALLBACK", t4.getPhoneSource());
        assertTrue(t4.isFalseSos());
        assertEquals("Đính chính: bấm nhầm (đã an toàn)", t4.getStatusText());
    }

    @Test
    void respond_whenDeliveryStatusFailedAndPermitted_promotesDeliveredAndSetsAck() {
        alert.setDeliveryStatus(DeliveryStatus.FAILED);
        alert.setExpiresAt(alert.getSentAt().plusMinutes(15));
        openSosRequest.setAssignedTo(Counselor.builder().counselorId(3).fullName("Phạm Quang Thịnh")
                .internalPhone("0281234567").build());
        when(emergencyAlertRepository.findByIdWithDetails(501)).thenReturn(Optional.of(alert));
        when(emergencyAlertRepository.saveAndFlush(any())).thenReturn(alert);
        when(sharingPermissionService.canReceiveAlerts(contact)).thenReturn(true);
        when(systemConfigRepository.findById(com.se100.se100backend.repository.SystemConfigRepository.CONFIG_ID))
                .thenReturn(Optional.of(SystemConfig.builder().contactResponseDeadlineMinutes(7).build()));

        ContactAlertDetailResponse detail = service.respond(contactUser, 501, ContactAlertResponseAction.CAN_HELP);

        assertEquals(DeliveryStatus.DELIVERED, alert.getDeliveryStatus());
        assertNotNull(alert.getRecipientAck());
        assertTrue(alert.getExpiresAt().isAfter(alert.getSentAt()));
        assertEquals("0281234567", detail.getCounselorPhone());
        assertEquals("ASSIGNED_COUNSELOR", detail.getPhoneSource());
        verify(emergencyAlertRepository).saveAndFlush(alert);
    }

    @Test
    void isDialableFromOutside_rejectsShortInternalExtensions() {
        assertFalse(ContactAlertServiceImpl.isDialableFromOutside("123"));
        assertFalse(ContactAlertServiceImpl.isDialableFromOutside("9101"));
        assertFalse(ContactAlertServiceImpl.isDialableFromOutside(" "));
        assertTrue(ContactAlertServiceImpl.isDialableFromOutside("0281234567"));
        assertTrue(ContactAlertServiceImpl.isDialableFromOutside("+84 987 654 321"));
    }

    @Test
    void getAlertDetail_assignedCounselorWithShortExtension_doesNotExposeIt() {
        openSosRequest.setAssignedTo(Counselor.builder().counselorId(3).fullName("Phạm Quang Thịnh")
                .internalPhone("123").build());
        when(emergencyAlertRepository.findByIdWithDetails(501)).thenReturn(Optional.of(alert));
        when(sharingPermissionService.canReceiveAlerts(contact)).thenReturn(true);

        ContactAlertDetailResponse detail = service.getAlertDetail(contactUser, 501);

        assertNotEquals("123", detail.getCounselorPhone());
        assertNotEquals("ASSIGNED_COUNSELOR", detail.getPhoneSource());
    }

    @Test
    void getAlertDetail_whenDeliveryStatusFailedAndRevoked_returnsReadOnlyWithoutMutation() {
        alert.setDeliveryStatus(DeliveryStatus.FAILED);
        when(emergencyAlertRepository.findByIdWithDetails(501)).thenReturn(Optional.of(alert));
        when(sharingPermissionService.canReceiveAlerts(contact)).thenReturn(false);

        ContactAlertDetailResponse detail = service.getAlertDetail(contactUser, 501);

        assertEquals(DeliveryStatus.FAILED, alert.getDeliveryStatus());
        assertNull(alert.getRecipientAck());
        verify(emergencyAlertRepository, never()).save(any());
    }

    @Test
    void respond_whenDeliveryStatusFailedAndPermitted_promotesDeliveredAndSaves() {
        alert.setDeliveryStatus(DeliveryStatus.FAILED);
        when(emergencyAlertRepository.findByIdWithDetails(501)).thenReturn(Optional.of(alert));
        when(emergencyAlertRepository.saveAndFlush(any())).thenReturn(alert);
        when(sharingPermissionService.canReceiveAlerts(contact)).thenReturn(true);

        ContactAlertDetailResponse detail = service.respond(contactUser, 501, ContactAlertResponseAction.CAN_HELP);

        assertEquals(DeliveryStatus.DELIVERED, alert.getDeliveryStatus());
        assertNotNull(alert.getRecipientAck());
        assertTrue(detail.getCanHelp());
        verify(emergencyAlertRepository).saveAndFlush(alert);
    }
}
