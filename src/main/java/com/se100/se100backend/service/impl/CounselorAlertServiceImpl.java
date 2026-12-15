package com.se100.se100backend.service.impl;

import com.se100.se100backend.config.TimeConfig;
import com.se100.se100backend.dto.sos.CounselorAlertContextResponse;
import com.se100.se100backend.dto.sos.CreateCounselorAlertRequest;
import com.se100.se100backend.entity.*;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.service.CounselorAlertService;
import com.se100.se100backend.service.DeviceTokenService;
import com.se100.se100backend.service.FcmPushService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
public class CounselorAlertServiceImpl implements CounselorAlertService {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final int DEFAULT_ALERT_TTL_MINUTES = 15;
    private final SecureRandom secureRandom = new SecureRandom();

    private final StudentRepository studentRepository;
    private final CounselorRepository counselorRepository;
    private final SupportRequestRepository supportRequestRepository;
    private final SupportProfileRepository supportProfileRepository;
    private final EmergencyContactRepository emergencyContactRepository;
    private final EmergencyAlertRepository emergencyAlertRepository;
    private final RequestActionRepository requestActionRepository;
    private final SystemConfigRepository systemConfigRepository;
    private final DeviceTokenService deviceTokenService;
    private final FcmPushService fcmPushService;
    private final SystemLogService systemLogService;

    @Override
    @Transactional(readOnly = true)
    public CounselorAlertContextResponse getAlertContext(User counselorUser, Integer studentId, Integer requestId) {
        counselorRepository.findById(counselorUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.COUNSELOR_NOT_FOUND));

        Student student = studentRepository.findById(studentId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        SupportRequest req = null;
        if (requestId != null) {
            req = supportRequestRepository.findById(requestId)
                    .filter(r -> r.getDeletedAt() == null && r.getStudent().getStudentId().equals(studentId))
                    .orElseThrow(() -> new AppException(ErrorCode.REQUEST_NOT_FOUND));
        }

        List<CounselorAlertContextResponse.ContactOption> contacts = emergencyContactRepository
                .findActiveByStudentId(studentId)
                .stream()
                .map(c -> CounselorAlertContextResponse.ContactOption.builder()
                        .contactId(c.getContactId())
                        .priority(c.getPriority())
                        .fullName(c.getFullName())
                        .relationship(c.getRelationship())
                        .phoneNumber(c.getPhoneNumber())
                        .verified(Boolean.TRUE.equals(c.getIsVerified()))
                        .alertPermission(Boolean.TRUE.equals(c.getAlertPermission()))
                        .eligibleRecipient(Boolean.TRUE.equals(c.getIsVerified())
                                && Boolean.TRUE.equals(c.getAlertPermission())
                                && c.getUser() != null)
                        .build())
                .toList();

        return CounselorAlertContextResponse.builder()
                .student(CounselorAlertContextResponse.StudentInfo.builder()
                        .studentId(student.getStudentId())
                        .studentCode(student.getStudentCode())
                        .fullName(student.getFullName())
                        .phoneNumber(student.getPhoneNumber())
                        .faculty(student.getFaculty())
                        .build())
                .request(req == null ? null : CounselorAlertContextResponse.RequestInfo.builder()
                        .requestId(req.getRequestId())
                        .requestCode(req.getRequestCode())
                        .source(req.getSource())
                        .status(req.getStatus())
                        .build())
                .profileId(req != null && req.getProfile() != null ? req.getProfile().getProfileId() : null)
                .contacts(contacts)
                .build();
    }

    @Override
    @Transactional
    public Integer createManualAlert(User counselorUser, CreateCounselorAlertRequest body) {
        Counselor counselor = counselorRepository.findById(counselorUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.COUNSELOR_NOT_FOUND));
        Student student = studentRepository.findById(body.getStudentId())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        List<Integer> contactIds = body.getContactIds() == null ? List.of() : body.getContactIds().stream().distinct().toList();
        if (contactIds.isEmpty() && !body.isIncludeSchool()) {
            throw new AppException(ErrorCode.REQUEST_STATUS_INVALID_FOR_ACKNOWLEDGE, "Chọn ít nhất một người nhận cảnh báo");
        }

        SupportProfile profile = body.getProfileId() == null ? null :
                supportProfileRepository.findById(body.getProfileId()).orElse(null);

        List<EmergencyContact> activeContacts = emergencyContactRepository.findActiveByStudentId(student.getStudentId());
        Map<Integer, EmergencyContact> contactMap = new HashMap<>();
        EmergencyContact eligiblePrimary = null;
        for (EmergencyContact c : activeContacts) {
            contactMap.put(c.getContactId(), c);
            if (Integer.valueOf(1).equals(c.getPriority())
                    && Boolean.TRUE.equals(c.getIsVerified())
                    && Boolean.TRUE.equals(c.getAlertPermission())) {
                eligiblePrimary = c;
            }
        }

        String requestedAlternateReason = hasText(body.getAlternateReason()) ? body.getAlternateReason().trim() : null;
        Map<Integer, EmergencyContact> validatedContacts = new LinkedHashMap<>();
        Map<Integer, String> alternateReasons = new HashMap<>();
        for (Integer contactId : contactIds) {
            EmergencyContact contact = contactMap.get(contactId);
            if (contact == null || !Boolean.TRUE.equals(contact.getIsVerified())
                    || !Boolean.TRUE.equals(contact.getAlertPermission()) || contact.getUser() == null) {
                throw new AppException(ErrorCode.CONTACT_NOT_VERIFIED,
                        "Người liên hệ chưa xác minh hoặc không có quyền nhận cảnh báo");
            }

            String alternateReason = requestedAlternateReason;
            if (Integer.valueOf(2).equals(contact.getPriority()) && eligiblePrimary != null && alternateReason == null) {
                if (contactIds.contains(eligiblePrimary.getContactId())) {
                    alternateReason = "Gửi cảnh báo song song cùng người liên hệ chính";
                } else {
                    throw new AppException(ErrorCode.INVALID_REQUEST,
                            "Khi bỏ qua người liên hệ chính (ưu tiên 1), vui lòng nhập lý do chọn người thay thế");
                }
            }
            validatedContacts.put(contactId, contact);
            alternateReasons.put(contactId, alternateReason);
        }

        LocalDateTime now = LocalDateTime.now(com.se100.se100backend.config.TimeConfig.DEFAULT_ZONE);
        SupportRequest req;
        if (body.getRequestId() != null) {
            req = supportRequestRepository.findById(body.getRequestId())
                    .filter(r -> r.getDeletedAt() == null && r.getStudent().getStudentId().equals(student.getStudentId()))
                    .orElseThrow(() -> new AppException(ErrorCode.REQUEST_NOT_FOUND));
            if (req.getStatus() == RequestStatus.CLOSED) {
                throw new AppException(ErrorCode.EVENT_ALREADY_CLOSED);
            }
        } else {
            // fn_request_rules: INSERT bắt buộc Status = 'PENDING'; ck_req_severity_audit: có SeverityLevel phải có decidedBy/At
            SupportRequest created = supportRequestRepository.saveAndFlush(SupportRequest.builder()
                    .requestCode(generateCode())
                    .student(student)
                    .profile(profile)
                    .createdBy(counselorUser)
                    .assignedTo(counselor)
                    .source(RequestSource.COUNSELOR_INITIATED)
                    .status(RequestStatus.PENDING)
                    .severityLevel(SeverityLevel.EMERGENCY)
                    .severityDecidedBy(counselor)
                    .severityDecidedAt(now)
                    .description(body.getReason().trim())
                    .contactPhone(student.getPhoneNumber())
                    .build());
            LocalDateTime ackTime = LocalDateTime.now(com.se100.se100backend.config.TimeConfig.DEFAULT_ZONE);
            if (created.getCreatedAt() != null && ackTime.isBefore(created.getCreatedAt())) {
                ackTime = created.getCreatedAt();
            }
            now = ackTime;
            created.setStatus(RequestStatus.ACKNOWLEDGED);
            created.setAcknowledgedAt(ackTime);
            req = supportRequestRepository.saveAndFlush(created);
        }

        int deadlineMinutes = resolveContactResponseDeadlineMinutes();
        int createdCount = 0;
        boolean anyContactDelivered = false;
        int failedContacts = 0;
        List<String> skippedContacts = new ArrayList<>();
        for (Map.Entry<Integer, EmergencyContact> entry : validatedContacts.entrySet()) {
            Integer contactId = entry.getKey();
            EmergencyContact contact = entry.getValue();
            String alternateReason = alternateReasons.get(contactId);

            // Mỗi người liên hệ chỉ có một cảnh báo/sự kiện (uq_emergency_alerts_request_contact).
            // Cảnh báo FAILED được gửi lại ngay trên bản ghi đó (fn_alert_rules cho phép); còn lại thì bỏ qua và báo rõ.
            EmergencyAlert existing = emergencyAlertRepository.findByRequestRequestIdAndContactContactIdAndDeletedAtIsNull(
                    req.getRequestId(), contactId).orElse(null);
            if (existing != null && existing.getDeliveryStatus() != DeliveryStatus.FAILED) {
                skippedContacts.add(contact.getFullName());
                continue;
            }

            EmergencyAlert alert = existing != null ? existing : emergencyAlertRepository.save(EmergencyAlert.builder()
                    .request(req)
                    .recipientType(RecipientType.CONTACT)
                    .contact(contact)
                    .sharingBasis(SharingBasis.CONSENT)
                    .usedSchoolFallback(false)
                    .alternateRecipientReason(alternateReason)
                    .deliveryStatus(DeliveryStatus.PENDING)
                    .expiresAt(now.plusMinutes(deadlineMinutes))
                    .createdBy(counselorUser)
                    .build());
            if (existing != null) {
                alert.setExpiresAt(now.plusMinutes(deadlineMinutes));
            }

            List<DeviceToken> tokens = deviceTokenService.findByUserId(contact.getUser().getUserId());
            boolean anySent = false;
            for (DeviceToken dt : tokens) {
                FcmPushService.PushResult pushResult = fcmPushService.sendSosAlert(dt.getFcmToken(), alert.getAlertId());
                if (pushResult.status() == FcmPushService.Status.SENT) {
                    anySent = true;
                } else if (pushResult.status() == FcmPushService.Status.INVALID_TOKEN) {
                    deviceTokenService.deleteInvalidToken(dt.getFcmToken());
                }
            }
            alert.setDeliveryStatus(anySent ? DeliveryStatus.DELIVERED : DeliveryStatus.FAILED);
            alert.setSentAt(now);
            emergencyAlertRepository.save(alert);
            if (anySent) {
                anyContactDelivered = true;
            } else {
                failedContacts++;
            }
            createdCount++;
        }

        if (createdCount == 0 && !body.isIncludeSchool()) {
            throw new AppException(ErrorCode.INVALID_REQUEST,
                    "Đã có cảnh báo đang gửi hoặc đã gửi tới " + String.join(", ", skippedContacts)
                            + " cho sự kiện này; không gửi trùng.");
        }

        if (body.isIncludeSchool()) {
            emergencyAlertRepository.save(EmergencyAlert.builder()
                    .request(req)
                    .recipientType(RecipientType.SCHOOL_FOCAL_POINT)
                    .sharingBasis(SharingBasis.CONSENT)
                    .usedSchoolFallback(true)
                    .alternateRecipientReason(hasText(body.getAlternateReason()) ? body.getAlternateReason().trim() : body.getReason().trim())
                    .deliveryStatus(DeliveryStatus.DELIVERED)
                    .sentAt(now)
                    .expiresAt(now.plusMinutes(deadlineMinutes))
                    .createdBy(counselorUser)
                    .build());
            createdCount++;
        } else if (failedContacts > 0 && !anyContactDelivered && req.getStatus() != RequestStatus.CLOSED) {
            req.setStatus(RequestStatus.NEED_RECONTACT);
            supportRequestRepository.save(req);
        }

        requestActionRepository.save(RequestAction.builder()
                .request(req)
                .actionType("ALERT_CREATED")
                .note("Chuyên viên chủ động gửi " + createdCount + " cảnh báo: " + body.getReason().trim()
                        + (skippedContacts.isEmpty() ? "" : " (bỏ qua vì đã có cảnh báo: " + String.join(", ", skippedContacts) + ")"))
                .performedBy(counselor)
                .build());

        systemLogService.log(counselorUser, "CREATE_MANUAL_ALERT", "SupportRequest", req.getRequestId(),
                LogResult.SUCCESS, "Khởi tạo cảnh báo cho " + req.getRequestCode());

        return req.getRequestId();
    }

    private int resolveContactResponseDeadlineMinutes() {
        if (systemConfigRepository == null) {
            return DEFAULT_ALERT_TTL_MINUTES;
        }
        return systemConfigRepository.findById(SystemConfigRepository.CONFIG_ID)
                .map(SystemConfig::getContactResponseDeadlineMinutes)
                .filter(m -> m > 0)
                .orElse(DEFAULT_ALERT_TTL_MINUTES);
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    private String generateCode() {
        String date = LocalDate.now(TimeConfig.DEFAULT_ZONE).format(DATE_FORMATTER);
        StringBuilder sb = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            sb.append(CODE_ALPHABET.charAt(secureRandom.nextInt(CODE_ALPHABET.length())));
        }
        return "CB-" + date + "-" + sb;
    }
}
