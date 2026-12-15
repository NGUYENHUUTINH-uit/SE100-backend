package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.sos.CreateCounselorAlertRequest;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.DeviceTokenService;
import com.se100.se100backend.service.FcmPushService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CounselorAlertServiceImplTest {

    @Mock
    private StudentRepository studentRepository;
    @Mock
    private CounselorRepository counselorRepository;
    @Mock
    private SupportRequestRepository supportRequestRepository;
    @Mock
    private SupportProfileRepository supportProfileRepository;
    @Mock
    private EmergencyContactRepository emergencyContactRepository;
    @Mock
    private EmergencyAlertRepository emergencyAlertRepository;
    @Mock
    private RequestActionRepository requestActionRepository;
    @Mock
    private SystemConfigRepository systemConfigRepository;
    @Mock
    private DeviceTokenService deviceTokenService;
    @Mock
    private FcmPushService fcmPushService;
    @Mock
    private SystemLogService systemLogService;

    @InjectMocks
    private CounselorAlertServiceImpl service;

    private User counselorUser;
    private Counselor counselor;
    private Student student;
    private EmergencyContact eligibleContact;
    private EmergencyContact revokedContact;

    @BeforeEach
    void setUp() {
        counselorUser = User.builder().userId(10).username("c1").role(UserRole.COUNSELOR).status(UserStatus.ACTIVE).build();
        counselor = Counselor.builder().counselorId(10).user(counselorUser).fullName("Nguyễn Lan Anh").build();
        student = Student.builder().studentId(20).studentCode("SV020").fullName("Trần Văn B").phoneNumber("0909123456").build();
        User contactUser = User.builder().userId(30).username("ct1").role(UserRole.CONTACT).status(UserStatus.ACTIVE).build();
        eligibleContact = EmergencyContact.builder()
                .contactId(100)
                .student(student)
                .user(contactUser)
                .priority(1)
                .fullName("Mẹ B")
                .relationship("Mẹ")
                .phoneNumber("0911222333")
                .isVerified(true)
                .alertPermission(true)
                .build();
        revokedContact = EmergencyContact.builder()
                .contactId(101)
                .student(student)
                .user(contactUser)
                .priority(2)
                .fullName("Bố B")
                .relationship("Bố")
                .phoneNumber("0911444555")
                .isVerified(true)
                .alertPermission(false)
                .build();
    }

    @Test
    void createManualAlert_rejectsContactWithoutAlertPermission() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselor));
        when(studentRepository.findById(20)).thenReturn(Optional.of(student));
        when(emergencyContactRepository.findActiveByStudentId(20)).thenReturn(List.of(eligibleContact, revokedContact));

        CreateCounselorAlertRequest req = new CreateCounselorAlertRequest();
        req.setStudentId(20);
        req.setReason("Sinh viên có dấu hiệu nguy cơ cao");
        req.setContactIds(List.of(101));

        assertThatThrownBy(() -> service.createManualAlert(counselorUser, req))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.CONTACT_NOT_VERIFIED));
        verify(supportRequestRepository, never()).saveAndFlush(any());
        verify(emergencyAlertRepository, never()).save(any());
    }

    @Test
    void createManualAlert_setsAcknowledgedAtAtLeastCreatedAt() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselor));
        when(studentRepository.findById(20)).thenReturn(Optional.of(student));
        when(emergencyContactRepository.findActiveByStudentId(20)).thenReturn(List.of(eligibleContact));
        LocalDateTime futureCreatedAt = LocalDateTime.now(com.se100.se100backend.config.TimeConfig.DEFAULT_ZONE).plusSeconds(5);
        when(supportRequestRepository.saveAndFlush(any())).thenAnswer(inv -> {
            SupportRequest r = inv.getArgument(0);
            r.setRequestId(502);
            if (r.getCreatedAt() == null) {
                r.setCreatedAt(futureCreatedAt);
            }
            return r;
        });
        when(emergencyAlertRepository.findByRequestRequestIdAndContactContactIdAndDeletedAtIsNull(502, 100))
                .thenReturn(Optional.empty());
        when(emergencyAlertRepository.save(any())).thenAnswer(inv -> {
            EmergencyAlert a = inv.getArgument(0);
            if (a.getAlertId() == null) a.setAlertId(701);
            return a;
        });
        when(deviceTokenService.findByUserId(30)).thenReturn(List.of());

        CreateCounselorAlertRequest req = new CreateCounselorAlertRequest();
        req.setStudentId(20);
        req.setReason("Cần gia đình phối hợp");
        req.setContactIds(List.of(100));

        service.createManualAlert(counselorUser, req);

        verify(supportRequestRepository, times(2)).saveAndFlush(argThat(r ->
                r.getAcknowledgedAt() == null || !r.getAcknowledgedAt().isBefore(r.getCreatedAt())));
    }

    @Test
    void createManualAlert_sendsFcmAndRecordsActionForEligibleContact() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselor));
        when(studentRepository.findById(20)).thenReturn(Optional.of(student));
        when(supportRequestRepository.saveAndFlush(any())).thenAnswer(inv -> {
            SupportRequest r = inv.getArgument(0);
            r.setRequestId(501);
            return r;
        });
        when(emergencyContactRepository.findActiveByStudentId(20)).thenReturn(List.of(eligibleContact));
        when(emergencyAlertRepository.findByRequestRequestIdAndContactContactIdAndDeletedAtIsNull(501, 100))
                .thenReturn(Optional.empty());
        when(emergencyAlertRepository.save(any())).thenAnswer(inv -> {
            EmergencyAlert a = inv.getArgument(0);
            if (a.getAlertId() == null) a.setAlertId(700);
            return a;
        });
        when(deviceTokenService.findByUserId(30)).thenReturn(List.of(DeviceToken.builder().fcmToken("fcm-token-1").build()));
        when(fcmPushService.sendSosAlert("fcm-token-1", 700)).thenReturn(FcmPushService.PushResult.sent());

        CreateCounselorAlertRequest req = new CreateCounselorAlertRequest();
        req.setStudentId(20);
        req.setReason("Cần gia đình phối hợp");
        req.setContactIds(List.of(100));

        Integer resultId = service.createManualAlert(counselorUser, req);

        assertThat(resultId).isEqualTo(501);
        verify(fcmPushService).sendSosAlert("fcm-token-1", 700);
        verify(requestActionRepository).save(argThat(a -> "ALERT_CREATED".equals(a.getActionType())));
        verify(systemLogService).log(eq(counselorUser), eq("CREATE_MANUAL_ALERT"), eq("SupportRequest"), eq(501),
                eq(LogResult.SUCCESS), anyString());
    }

    private CreateCounselorAlertRequest followUpAlert() {
        SupportRequest existingReq = SupportRequest.builder().requestId(600).student(student)
                .status(RequestStatus.ACKNOWLEDGED).requestCode("REQ-600").build();
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselor));
        when(studentRepository.findById(20)).thenReturn(Optional.of(student));
        when(emergencyContactRepository.findActiveByStudentId(20)).thenReturn(List.of(eligibleContact));
        when(supportRequestRepository.findById(600)).thenReturn(Optional.of(existingReq));
        CreateCounselorAlertRequest req = new CreateCounselorAlertRequest();
        req.setStudentId(20);
        req.setRequestId(600);
        req.setReason("Gửi lại cảnh báo");
        req.setContactIds(List.of(100));
        return req;
    }

    @Test
    void createManualAlert_resendsPreviouslyFailedAlertInPlace() {
        CreateCounselorAlertRequest req = followUpAlert();
        EmergencyAlert failed = EmergencyAlert.builder().alertId(710).contact(eligibleContact)
                .deliveryStatus(DeliveryStatus.FAILED).build();
        when(emergencyAlertRepository.findByRequestRequestIdAndContactContactIdAndDeletedAtIsNull(600, 100))
                .thenReturn(Optional.of(failed));
        when(deviceTokenService.findByUserId(30)).thenReturn(List.of(DeviceToken.builder().fcmToken("fcm-token-1").build()));
        when(fcmPushService.sendSosAlert("fcm-token-1", 710)).thenReturn(FcmPushService.PushResult.sent());

        service.createManualAlert(counselorUser, req);

        verify(fcmPushService).sendSosAlert("fcm-token-1", 710);
        assertThat(failed.getDeliveryStatus()).isEqualTo(DeliveryStatus.DELIVERED);
        verify(emergencyAlertRepository).save(failed);
    }

    @Test
    void createManualAlert_rejectsWhenEveryContactAlreadyHasAnActiveAlert() {
        CreateCounselorAlertRequest req = followUpAlert();
        when(emergencyAlertRepository.findByRequestRequestIdAndContactContactIdAndDeletedAtIsNull(600, 100))
                .thenReturn(Optional.of(EmergencyAlert.builder().alertId(711).deliveryStatus(DeliveryStatus.DELIVERED).build()));

        assertThatThrownBy(() -> service.createManualAlert(counselorUser, req))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.INVALID_REQUEST));
        verify(fcmPushService, never()).sendSosAlert(anyString(), anyInt());
        verify(requestActionRepository, never()).save(any());
    }

    @Test
    void createManualAlert_usesDynamicContactResponseDeadlineMinutes() {
        when(counselorRepository.findById(10)).thenReturn(Optional.of(counselor));
        when(studentRepository.findById(20)).thenReturn(Optional.of(student));
        when(emergencyContactRepository.findActiveByStudentId(20)).thenReturn(List.of(eligibleContact));
        when(systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID))
                .thenReturn(Optional.of(SystemConfig.builder().contactResponseDeadlineMinutes(7).build()));
        when(supportRequestRepository.saveAndFlush(any())).thenAnswer(inv -> {
            SupportRequest r = inv.getArgument(0);
            r.setRequestId(503);
            return r;
        });
        when(emergencyAlertRepository.findByRequestRequestIdAndContactContactIdAndDeletedAtIsNull(503, 100))
                .thenReturn(Optional.empty());
        when(emergencyAlertRepository.save(any())).thenAnswer(inv -> {
            EmergencyAlert a = inv.getArgument(0);
            if (a.getAlertId() == null) a.setAlertId(702);
            return a;
        });
        when(deviceTokenService.findByUserId(30)).thenReturn(List.of());

        CreateCounselorAlertRequest req = new CreateCounselorAlertRequest();
        req.setStudentId(20);
        req.setReason("Kiểm tra thời hạn phản hồi động");
        req.setContactIds(List.of(100));

        service.createManualAlert(counselorUser, req);

        verify(emergencyAlertRepository, atLeastOnce()).save(argThat(a ->
                a.getSentAt() != null && a.getExpiresAt() != null
                        && java.time.Duration.between(a.getSentAt(), a.getExpiresAt()).toMinutes() == 7));
    }
}
