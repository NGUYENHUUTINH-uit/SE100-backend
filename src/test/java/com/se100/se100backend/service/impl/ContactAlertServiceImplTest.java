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
    void getAlerts_computesNoResponseAfter10MinutesAtReadTime() {
        when(emergencyContactRepository.findActiveByUserId(21)).thenReturn(List.of(contact));
        when(emergencyAlertRepository.findAllByContactUserIdWithDetails(21, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(alert)));

        ContactAlertsListResponse response = service.getAlerts(contactUser, 0, 20);

        assertEquals(1, response.getActiveAlerts().size());
        assertTrue(response.getActiveAlerts().get(0).isNoResponse());
        assertEquals("Chưa phản hồi", response.getActiveAlerts().get(0).getStatusText());
    }

    @Test
    void getAlertDetail_otherUser_throwsUnauthorized() {
        when(emergencyAlertRepository.findByIdWithDetails(501)).thenReturn(Optional.of(alert));

        AppException ex = assertThrows(AppException.class, () -> service.getAlertDetail(otherContactUser, 501));
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode());
    }

    @Test
    void getAlertDetail_firstOpen_setsRecipientAckAndReturnsLocationWhenAllowed() {
        when(emergencyAlertRepository.findByIdWithDetails(501)).thenReturn(Optional.of(alert));
        when(sharingPermissionService.canReceiveAlerts(contact)).thenReturn(true);

        ContactAlertDetailResponse detail = service.getAlertDetail(contactUser, 501);

        assertNotNull(alert.getRecipientAck());
        assertFalse(detail.isNoResponse());
        assertEquals(10.87, detail.getLatitude());
        assertEquals(106.80, detail.getLongitude());
        verify(emergencyAlertRepository).save(alert);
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
}
