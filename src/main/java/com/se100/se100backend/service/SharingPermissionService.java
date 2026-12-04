package com.se100.se100backend.service;

import com.se100.se100backend.dto.contact.ConsentHistoryResponse;
import com.se100.se100backend.dto.contact.ContactInvitationResponse;
import com.se100.se100backend.entity.EmergencyContact;
import com.se100.se100backend.entity.User;

import java.util.List;

/**
 * Quyền nhận cảnh báo SOS của người liên hệ (UC-LH03, UC-LH04; FR-08, FR-09).
 * Chấp nhận lời mời KHÔNG bật quyền: sinh viên phải cấp riêng cho từng người.
 */
public interface SharingPermissionService {

    /**
     * Sinh viên bật / tắt quyền nhận cảnh báo của một người liên hệ đã chấp nhận lời mời.
     * Mỗi lần đổi trạng thái ghi một dòng Consent_History; tắt quyền thì hủy cảnh báo đang chờ gửi.
     */
    ContactInvitationResponse setAlertPermission(User student, Integer contactId, boolean enabled);

    /**
     * UC-LH01 (SE1-20): sinh viên xóa một người liên hệ.
     * Lời mời đang chờ: thu hồi như {@code DELETE /invitations/{id}}.
     * Người đã chấp nhận: thu hồi quyền nhận cảnh báo (ghi Consent_History, hủy cảnh báo đang chờ) rồi xóa mềm.
     */
    void removeContact(User student, Integer contactId);

    /** Lịch sử cấp / thu hồi quyền của một người liên hệ, mới nhất trước */
    List<ConsentHistoryResponse> history(User student, Integer contactId);

    /**
     * UC-LH04: gọi NGAY TRƯỚC mỗi lượt gửi cảnh báo (kể cả tin đang chờ gửi lại).
     * Chỉ true khi người liên hệ chưa bị xóa, đã chấp nhận và xác minh lời mời, đang được cấp quyền,
     * và tài khoản CONTACT còn hoạt động.
     */
    boolean canReceiveAlerts(EmergencyContact contact);
}
