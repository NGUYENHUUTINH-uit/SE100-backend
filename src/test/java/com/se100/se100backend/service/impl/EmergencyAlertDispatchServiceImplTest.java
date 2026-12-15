package com.se100.se100backend.service.impl;

import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.DeviceTokenService;
import com.se100.se100backend.service.EmailService;
import com.se100.se100backend.service.FcmPushService;
import com.se100.se100backend.service.SharingPermissionService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmergencyAlertDispatchServiceImplTest {

    @Mock
    private SupportRequestRepository supportRequestRepository;
    @Mock
    private StudentConsentRepository studentConsentRepository;
    @Mock
    private EmergencyContactRepository emergencyContactRepository;
    @Mock
    private EmergencyAlertRepository emergencyAlertRepository;
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private SharingPermissionService sharingPermissionService;
    @Mock
    private DeviceTokenService deviceTokenService;
    @Mock
    private FcmPushService fcmPushService;
    @Mock
    private SystemLogService systemLogService;
    @Mock
    private PlatformTransactionManager transactionManager;

    private EmergencyAlertDispatchServiceImpl service;

    private User studentUser;
    private Student student;
    private SupportRequest sosRequest;
    private EmergencyContact contact1;
    private EmergencyContact contact2;

    @BeforeEach
    void setUp() {
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        service = new EmergencyAlertDispatchServiceImpl(
                supportRequestRepository,
                studentConsentRepository,
                emergencyContactRepository,
                emergencyAlertRepository,
                notificationRepository,
                userRepository,
                sharingPermissionService,
                deviceTokenService,
                fcmPushService,
                systemLogService,
                transactionManager
        );

        studentUser = User.builder().userId(1).username("sv01").role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();
        student = Student.builder().studentId(1).user(studentUser).studentCode("24520001").fullName("Sinh Viên A").build();
        sosRequest = SupportRequest.builder()
                .requestId(100)
                .requestCode("SOS-20261127-AAAAAA")
                .student(student)
                .createdBy(studentUser)
                .source(RequestSource.STUDENT_SOS)
                .status(RequestStatus.PENDING)
                .build();

        User contactUser1 = User.builder().userId(21).username("0901111111").role(UserRole.CONTACT).status(UserStatus.ACTIVE).build();
        User contactUser2 = User.builder().userId(22).username("0902222222").role(UserRole.CONTACT).status(UserStatus.ACTIVE).build();

        contact1 = EmergencyContact.builder()
                .contactId(11).student(student).user(contactUser1).priority(1)
                .fullName("Mẹ").phoneNumber("0901111111").isVerified(true).alertPermission(true).build();
        contact2 = EmergencyContact.builder()
                .contactId(12).student(student).user(contactUser2).priority(2)
                .fullName("Bố").phoneNumber("0902222222").isVerified(true).alertPermission(true).build();
    }

    @Test
    void dispatch_bothEligibleContacts_sendsFcmAndMarksDelivered() {
        when(supportRequestRepository.findById(100)).thenReturn(Optional.of(sosRequest));
        when(studentConsentRepository.findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(1))
                .thenReturn(List.of(StudentConsent.builder().scopeType(ConsentScope.ALERT_CONDITIONS).action(ConsentAction.GRANTED).build()));
        when(emergencyContactRepository.findActiveByStudentId(1)).thenReturn(List.of(contact1, contact2));
        when(sharingPermissionService.canReceiveAlerts(any())).thenReturn(true);
        when(emergencyAlertRepository.findByRequestRequestIdAndContactContactIdAndDeletedAtIsNull(anyInt(), anyInt()))
                .thenReturn(Optional.empty());
        when(emergencyAlertRepository.saveAndFlush(any(EmergencyAlert.class))).thenAnswer(inv -> {
            EmergencyAlert a = inv.getArgument(0);
            a.setAlertId(a.getContact().getContactId() + 500);
            return a;
        });
        when(emergencyAlertRepository.findById(511)).thenReturn(Optional.of(
                EmergencyAlert.builder().alertId(511).contact(contact1).request(sosRequest).createdBy(studentUser).build()));
        when(emergencyAlertRepository.findById(512)).thenReturn(Optional.of(
                EmergencyAlert.builder().alertId(512).contact(contact2).request(sosRequest).createdBy(studentUser).build()));
        when(deviceTokenService.findByUserId(21)).thenReturn(List.of(DeviceToken.builder().fcmToken("t1").build()));
        when(deviceTokenService.findByUserId(22)).thenReturn(List.of(DeviceToken.builder().fcmToken("t2").build()));
        when(fcmPushService.sendSosAlert(anyString(), anyInt())).thenReturn(FcmPushService.PushResult.sent());

        service.dispatchForSosAsync(100, 1);

        verify(fcmPushService).sendSosAlert("t1", 511);
        verify(fcmPushService).sendSosAlert("t2", 512);
        verify(notificationRepository, times(2)).save(argThat(n -> n.getStatus() == NotificationStatus.SENT));
    }

    @Test
    void dispatch_consentRevoked_blocksAndLogs() {
        when(supportRequestRepository.findById(100)).thenReturn(Optional.of(sosRequest));
        when(studentConsentRepository.findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(1))
                .thenReturn(List.of(StudentConsent.builder().scopeType(ConsentScope.ALERT_CONDITIONS).action(ConsentAction.REVOKED).build()));

        service.dispatchForSosAsync(100, 1);

        verify(emergencyAlertRepository, never()).saveAndFlush(any());
        verify(fcmPushService, never()).sendSosAlert(anyString(), anyInt());
        verify(systemLogService).log(eq(studentUser), eq("SOS_ALERT_BLOCKED_CONSENT"), eq("Support_Requests"), eq(100), eq(LogResult.DENIED), anyString());
    }

    @Test
    void dispatch_noEligibleContact_logsAndDoesNotCreateAlert() {
        when(supportRequestRepository.findById(100)).thenReturn(Optional.of(sosRequest));
        when(studentConsentRepository.findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(1)).thenReturn(List.of());
        when(emergencyContactRepository.findActiveByStudentId(1)).thenReturn(List.of(contact1));
        when(sharingPermissionService.canReceiveAlerts(contact1)).thenReturn(false);

        service.dispatchForSosAsync(100, 1);

        verify(emergencyAlertRepository, never()).saveAndFlush(any());
        verify(systemLogService).log(eq(studentUser), eq("SOS_ALERT_NO_ELIGIBLE_CONTACT"), eq("Support_Requests"), eq(100), eq(LogResult.DENIED), anyString());
    }

    @Test
    void dispatch_duplicateAlert_skipsCreation() {
        when(supportRequestRepository.findById(100)).thenReturn(Optional.of(sosRequest));
        when(studentConsentRepository.findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(1)).thenReturn(List.of());
        when(emergencyContactRepository.findActiveByStudentId(1)).thenReturn(List.of(contact1));
        when(sharingPermissionService.canReceiveAlerts(contact1)).thenReturn(true);
        when(emergencyAlertRepository.findByRequestRequestIdAndContactContactIdAndDeletedAtIsNull(100, 11))
                .thenReturn(Optional.of(EmergencyAlert.builder().alertId(999).build()));

        service.dispatchForSosAsync(100, 1);

        verify(emergencyAlertRepository, never()).saveAndFlush(any());
        verify(fcmPushService, never()).sendSosAlert(anyString(), anyInt());
    }

    @Test
    void dispatch_missingCredentials_marksFailedWithoutFalseSuccess() {
        when(supportRequestRepository.findById(100)).thenReturn(Optional.of(sosRequest));
        when(studentConsentRepository.findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(1)).thenReturn(List.of());
        when(emergencyContactRepository.findActiveByStudentId(1)).thenReturn(List.of(contact1));
        when(sharingPermissionService.canReceiveAlerts(contact1)).thenReturn(true);
        when(emergencyAlertRepository.findByRequestRequestIdAndContactContactIdAndDeletedAtIsNull(100, 11))
                .thenReturn(Optional.empty());
        EmergencyAlert saved = EmergencyAlert.builder().alertId(511).contact(contact1).request(sosRequest).createdBy(studentUser).build();
        when(emergencyAlertRepository.saveAndFlush(any())).thenReturn(saved);
        when(emergencyAlertRepository.findById(511)).thenReturn(Optional.of(saved));
        when(deviceTokenService.findByUserId(21)).thenReturn(List.of(DeviceToken.builder().fcmToken("t1").build()));
        when(fcmPushService.sendSosAlert("t1", 511)).thenReturn(FcmPushService.PushResult.notConfigured("FIREBASE_NOT_CONFIGURED"));

        service.dispatchForSosAsync(100, 1);

        ArgumentCaptor<Notification> notifCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(notifCaptor.capture());
        assertEquals(NotificationStatus.FAILED, notifCaptor.getValue().getStatus());
        assertEquals("FIREBASE_NOT_CONFIGURED", notifCaptor.getValue().getErrorCode());
        assertEquals(DeliveryStatus.FAILED, saved.getDeliveryStatus());
    }

    @Test
    void dispatch_unregisteredToken_prunesTokenFromDb() {
        when(supportRequestRepository.findById(100)).thenReturn(Optional.of(sosRequest));
        when(studentConsentRepository.findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(1)).thenReturn(List.of());
        when(emergencyContactRepository.findActiveByStudentId(1)).thenReturn(List.of(contact1));
        when(sharingPermissionService.canReceiveAlerts(contact1)).thenReturn(true);
        when(emergencyAlertRepository.findByRequestRequestIdAndContactContactIdAndDeletedAtIsNull(100, 11))
                .thenReturn(Optional.empty());
        EmergencyAlert saved = EmergencyAlert.builder().alertId(511).contact(contact1).request(sosRequest).createdBy(studentUser).build();
        when(emergencyAlertRepository.saveAndFlush(any())).thenReturn(saved);
        when(emergencyAlertRepository.findById(511)).thenReturn(Optional.of(saved));
        when(deviceTokenService.findByUserId(21)).thenReturn(List.of(DeviceToken.builder().fcmToken("dead-token").build()));
        when(fcmPushService.sendSosAlert("dead-token", 511)).thenReturn(FcmPushService.PushResult.invalidToken("UNREGISTERED"));

        service.dispatchForSosAsync(100, 1);

        verify(deviceTokenService).deleteInvalidToken("dead-token");
        verify(systemLogService).log(isNull(), eq("FCM_TOKEN_PRUNED"), eq("Device_Tokens"), eq(21), eq(LogResult.SUCCESS), anyString());
        assertEquals(DeliveryStatus.FAILED, saved.getDeliveryStatus());
        assertNotNull(saved.getSentAt());
    }

    @Test
    void dispatch_priority2GetsAlternateReason_andTotalFailureMarksSosNeedRecontact() {
        when(supportRequestRepository.findById(100)).thenReturn(Optional.of(sosRequest));
        when(supportRequestRepository.findByIdForUpdate(100)).thenReturn(Optional.of(sosRequest));
        when(studentConsentRepository.findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(1)).thenReturn(List.of());
        when(emergencyContactRepository.findActiveByStudentId(1)).thenReturn(List.of(contact1, contact2));
        when(sharingPermissionService.canReceiveAlerts(any())).thenReturn(true);
        when(emergencyAlertRepository.findByRequestRequestIdAndContactContactIdAndDeletedAtIsNull(anyInt(), anyInt()))
                .thenReturn(Optional.empty());

        java.util.Map<Integer, EmergencyAlert> savedById = new java.util.HashMap<>();
        when(emergencyAlertRepository.saveAndFlush(any(EmergencyAlert.class))).thenAnswer(inv -> {
            EmergencyAlert a = inv.getArgument(0);
            int id = a.getContact().getContactId() + 500;
            a.setAlertId(id);
            savedById.put(id, a);
            return a;
        });
        when(emergencyAlertRepository.findById(511)).thenAnswer(inv -> Optional.of(savedById.get(511)));
        when(emergencyAlertRepository.findById(512)).thenAnswer(inv -> Optional.of(savedById.get(512)));
        when(emergencyAlertRepository.findActiveContactAlertsWithUserByRequestId(100))
                .thenAnswer(inv -> List.copyOf(savedById.values()));
        when(deviceTokenService.findByUserId(anyInt())).thenReturn(List.of());

        service.dispatchForSosAsync(100, 1);

        assertNull(savedById.get(511).getAlternateRecipientReason());
        assertNotNull(savedById.get(512).getAlternateRecipientReason());
        assertEquals(DeliveryStatus.FAILED, savedById.get(511).getDeliveryStatus());
        assertEquals(DeliveryStatus.FAILED, savedById.get(512).getDeliveryStatus());
        assertNotNull(savedById.get(511).getSentAt());
        assertEquals(RequestStatus.NEED_RECONTACT, sosRequest.getStatus());
        verify(systemLogService).log(isNull(), eq("SOS_MARKED_NEED_RECONTACT"), eq("SupportRequest"), eq(100), eq(LogResult.SUCCESS), anyString());
    }

    @Test
    void notifyContactsOnSosUpdate_sendsContactAlertUpdateToDeliveredContactsOnly() {
        EmergencyAlert delivered = EmergencyAlert.builder()
                .alertId(511).request(sosRequest).contact(contact1).deliveryStatus(DeliveryStatus.DELIVERED).build();
        EmergencyAlert failed = EmergencyAlert.builder()
                .alertId(512).request(sosRequest).contact(contact2).deliveryStatus(DeliveryStatus.FAILED).build();
        when(emergencyAlertRepository.findActiveContactAlertsWithUserByRequestId(100)).thenReturn(List.of(delivered, failed));
        when(deviceTokenService.findByUserId(21)).thenReturn(List.of(
                DeviceToken.builder().fcmToken("good-tok").build(),
                DeviceToken.builder().fcmToken("dead-tok").build()));
        when(fcmPushService.sendNotification(eq("good-tok"), any())).thenReturn(FcmPushService.PushResult.sent());
        when(fcmPushService.sendNotification(eq("dead-tok"), any())).thenReturn(FcmPushService.PushResult.invalidToken("UNREGISTERED"));

        service.notifyContactsOnSosUpdateAsync(100, "FALSE_SOS", "Đính chính SOS", "Sinh viên an toàn");

        verify(fcmPushService).sendNotification(eq("good-tok"), argThat(p ->
                "CONTACT_ALERT_UPDATE".equals(p.data().get("type"))
                        && "511".equals(p.data().get("alertId"))
                        && "FALSE_SOS".equals(p.data().get("updateKind"))));
        verify(deviceTokenService).deleteInvalidToken("dead-tok");
        verify(deviceTokenService, never()).findByUserId(22);
    }

    @Test
    void notifyStudentOnContactResponse_whenNotiMethodEmailOrNoToken_sendsEmailBackup() {
        student.setEmail("sv01@gm.uit.edu.vn");
        SystemConfigRepository cfgRepo = mock(SystemConfigRepository.class);
        EmailService emailService = mock(EmailService.class);
        EmergencyAlertDispatchServiceImpl wired = new EmergencyAlertDispatchServiceImpl(
                supportRequestRepository,
                studentConsentRepository,
                emergencyContactRepository,
                emergencyAlertRepository,
                notificationRepository,
                userRepository,
                sharingPermissionService,
                deviceTokenService,
                fcmPushService,
                systemLogService,
                transactionManager,
                null,
                null,
                cfgRepo,
                emailService,
                null
        );
        when(deviceTokenService.findByUserId(1)).thenReturn(List.of());
        when(cfgRepo.findById(SystemConfigRepository.CONFIG_ID)).thenReturn(Optional.of(
                SystemConfig.builder().configId(1).notiMethod(NotifyMethod.EMAIL).build()));
        when(supportRequestRepository.findById(100)).thenReturn(Optional.of(sosRequest));

        wired.notifyStudentOnContactResponseAsync(511, 100, 1);

        verify(emailService).sendEmergencyNotification(eq("sv01@gm.uit.edu.vn"), anyString(), anyString());
    }

    @Test
    void dispatchForSos_usesDynamicContactResponseDeadlineMinutes() {
        SystemConfigRepository cfgRepo = mock(SystemConfigRepository.class);
        when(cfgRepo.findById(SystemConfigRepository.CONFIG_ID)).thenReturn(Optional.of(
                SystemConfig.builder().configId(1).contactResponseDeadlineMinutes(7).build()));
        EmergencyAlertDispatchServiceImpl wired = new EmergencyAlertDispatchServiceImpl(
                supportRequestRepository,
                studentConsentRepository,
                emergencyContactRepository,
                emergencyAlertRepository,
                notificationRepository,
                userRepository,
                sharingPermissionService,
                deviceTokenService,
                fcmPushService,
                systemLogService,
                transactionManager,
                null,
                null,
                cfgRepo,
                null,
                null
        );
        when(supportRequestRepository.findById(100)).thenReturn(Optional.of(sosRequest));
        when(studentConsentRepository.findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(1)).thenReturn(List.of());
        when(emergencyContactRepository.findActiveByStudentId(1)).thenReturn(List.of(contact1));
        when(sharingPermissionService.canReceiveAlerts(contact1)).thenReturn(true);
        when(emergencyAlertRepository.findByRequestRequestIdAndContactContactIdAndDeletedAtIsNull(100, 11))
                .thenReturn(Optional.empty());
        ArgumentCaptor<EmergencyAlert> captor = ArgumentCaptor.forClass(EmergencyAlert.class);
        when(emergencyAlertRepository.saveAndFlush(captor.capture())).thenAnswer(inv -> {
            EmergencyAlert a = inv.getArgument(0);
            a.setAlertId(515);
            return a;
        });
        when(emergencyAlertRepository.findById(515)).thenAnswer(inv -> Optional.of(captor.getValue()));
        when(deviceTokenService.findByUserId(21)).thenReturn(List.of());

        wired.dispatchForSosAsync(100, 1);

        EmergencyAlert saved = captor.getValue();
        assertNotNull(saved.getExpiresAt());
        assertNotNull(saved.getSentAt());
        long diffMins = java.time.Duration.between(saved.getSentAt(), saved.getExpiresAt()).toMinutes();
        assertTrue(diffMins >= 6 && diffMins <= 7);
    }
}
