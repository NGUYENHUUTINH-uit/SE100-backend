package com.se100.se100backend.service.impl;


import com.se100.se100backend.config.TimeConfig;import com.se100.se100backend.dto.contact.ConsentHistoryResponse;
import com.se100.se100backend.dto.contact.ContactInvitationResponse;
import com.se100.se100backend.entity.ConsentHistory;
import com.se100.se100backend.entity.EmergencyContact;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ConsentAction;
import com.se100.se100backend.enums.DeliveryStatus;
import com.se100.se100backend.enums.InvitationStatus;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.ConsentHistoryRepository;
import com.se100.se100backend.repository.EmergencyAlertRepository;
import com.se100.se100backend.repository.EmergencyContactRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.service.ContactInvitationService;
import com.se100.se100backend.service.SharingPermissionService;
import com.se100.se100backend.service.SystemLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class SharingPermissionServiceImpl implements SharingPermissionService {

    static final String ACTION_GRANT = "CONTACT_ALERT_GRANT";
    static final String ACTION_REVOKE = "CONTACT_ALERT_REVOKE";
    static final String ACTION_REMOVE = "CONTACT_REMOVE";
    private static final String TARGET = "Emergency_Contacts";

    private final EmergencyContactRepository contactRepository;
    private final ConsentHistoryRepository consentHistoryRepository;
    private final EmergencyAlertRepository emergencyAlertRepository;
    private final StudentRepository studentRepository;
    private final SystemLogService systemLogService;
    private final ContactInvitationService contactInvitationService;

    @Override
    @Transactional
    public ContactInvitationResponse setAlertPermission(User studentUser, Integer contactId, boolean enabled) {
        EmergencyContact contact = findContactOfStudent(studentUser, contactId);

        // Chỉ cấp quyền cho người đã nhập đúng mã mời (FR-06: chưa xác minh thì không được chọn làm người nhận)
        if (enabled && !(contact.isAccepted() && Boolean.TRUE.equals(contact.getIsVerified()))) {
            throw new AppException(ErrorCode.CONTACT_NOT_VERIFIED);
        }

        // Bấm lại trạng thái hiện tại: không ghi thêm lịch sử
        if (Boolean.valueOf(enabled).equals(contact.getAlertPermission())) {
            return toResponse(contact);
        }

        LocalDateTime now = LocalDateTime.now(TimeConfig.DEFAULT_ZONE);
        contact.setAlertPermission(enabled);

        Student student = studentRepository.getReferenceById(studentUser.getUserId());
        consentHistoryRepository.save(ConsentHistory.builder()
                .contact(contact)
                .student(student)
                .action(enabled ? ConsentAction.GRANTED : ConsentAction.REVOKED)
                .actionBy(studentUser)
                .build());

        String note = null;
        if (!enabled) {
            // FR-09: thu hồi quyền thì hủy ngay các cảnh báo đang chờ gửi tới người này
            int cancelled = emergencyAlertRepository.cancelPendingForContact(
                    contactId, DeliveryStatus.PENDING, DeliveryStatus.CANCELLED, now);
            note = "cancelledPendingAlerts=" + cancelled;
        }
        systemLogService.log(studentUser, enabled ? ACTION_GRANT : ACTION_REVOKE, TARGET, contactId, LogResult.SUCCESS, note);
        return toResponse(contact);
    }

    @Override
    @Transactional
    public void removeContact(User studentUser, Integer contactId) {
        EmergencyContact contact = findContactOfStudent(studentUser, contactId);

        // Lời mời chưa được chấp nhận: dùng đúng luồng thu hồi lời mời đã có
        if (!contact.isAccepted()) {
            contactInvitationService.revoke(studentUser, contactId);
            return;
        }

        LocalDateTime now = LocalDateTime.now(TimeConfig.DEFAULT_ZONE);
        String note = null;
        if (Boolean.TRUE.equals(contact.getAlertPermission())) {
            // Xóa người liên hệ = thu hồi luôn quyền nhận cảnh báo (FR-09), giữ dấu vết trong Consent_History
            contact.setAlertPermission(false);
            consentHistoryRepository.save(ConsentHistory.builder()
                    .contact(contact)
                    .student(studentRepository.getReferenceById(studentUser.getUserId()))
                    .action(ConsentAction.REVOKED)
                    .actionBy(studentUser)
                    .build());
            int cancelled = emergencyAlertRepository.cancelPendingForContact(
                    contactId, DeliveryStatus.PENDING, DeliveryStatus.CANCELLED, now);
            note = "cancelledPendingAlerts=" + cancelled;
        }
        // Xóa mềm: giải phóng thứ tự ưu tiên và số điện thoại cho lời mời mới, giữ lịch sử cảnh báo cũ
        contact.setDeletedAt(now);
        systemLogService.log(studentUser, ACTION_REMOVE, TARGET, contactId, LogResult.SUCCESS, note);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConsentHistoryResponse> history(User studentUser, Integer contactId) {
        findContactOfStudent(studentUser, contactId);
        return consentHistoryRepository.findByContact_ContactIdOrderByCreatedAtDesc(contactId).stream()
                .map(ConsentHistoryResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canReceiveAlerts(EmergencyContact contact) {
        if (contact == null || contact.isDeleted()) {
            return false;
        }
        // Đọc lại từ DB: quyền có thể vừa bị thu hồi sau khi cảnh báo được xếp hàng
        return contactRepository.findById(contact.getContactId())
                .filter(found -> !found.isDeleted())
                .filter(EmergencyContact::isAccepted)
                .filter(found -> Boolean.TRUE.equals(found.getIsVerified()))
                .filter(found -> Boolean.TRUE.equals(found.getAlertPermission()))
                .filter(found -> found.getUser().isActive())
                .isPresent();
    }

    // ------------------------------------------------------------------ Hỗ trợ

    /** Người liên hệ (đã chấp nhận hoặc lời mời) thuộc chính sinh viên đang đăng nhập; không lộ dữ liệu của người khác */
    private EmergencyContact findContactOfStudent(User studentUser, Integer contactId) {
        return contactRepository.findById(contactId)
                .filter(found -> found.getDeletedAt() == null)
                .filter(found -> Objects.equals(found.getStudent().getStudentId(), studentUser.getUserId()))
                .orElseThrow(() -> new AppException(ErrorCode.CONTACT_NOT_FOUND));
    }

    private ContactInvitationResponse toResponse(EmergencyContact contact) {
        return ContactInvitationResponse.builder()
                .contactId(contact.getContactId())
                .fullName(contact.getFullName())
                .phoneNumber(contact.getPhoneNumber())
                .relationship(contact.getRelationship())
                .priority(contact.getPriority())
                .status(contact.isAccepted() ? InvitationStatus.ACCEPTED : InvitationStatus.PENDING)
                .invitedAt(contact.getCreatedAt())
                .isVerified(contact.getIsVerified())
                .alertPermission(contact.getAlertPermission())
                .build();
    }
}
