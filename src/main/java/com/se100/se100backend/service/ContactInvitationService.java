package com.se100.se100backend.service;

import com.se100.se100backend.dto.LinkedStudentResponse;
import com.se100.se100backend.dto.contact.ContactInvitationResponse;
import com.se100.se100backend.dto.contact.CreateContactInvitationRequest;
import com.se100.se100backend.dto.contact.InvitationCodeResponse;
import com.se100.se100backend.entity.User;

import java.util.List;

/**
 * Người liên hệ khẩn cấp chỉ đăng ký được qua lời mời của sinh viên:
 * sinh viên tạo lời mời (hạn 3 ngày) kèm mã OTP 6 số (hạn 15 phút, chỉ sinh viên thấy),
 * chuyển mã cho người thân; người thân đăng ký bằng đúng số điện thoại được mời + mã đó.
 */
public interface ContactInvitationService {

    // ---------- Phía sinh viên ----------

    List<ContactInvitationResponse> listForStudent(User student);

    InvitationCodeResponse invite(User student, CreateContactInvitationRequest request);

    /** Tạo mã mới cho lời mời đang chờ; mã cũ mất hiệu lực ngay */
    InvitationCodeResponse regenerateCode(User student, Integer contactId);

    void revoke(User student, Integer contactId);

    // ---------- Phía người liên hệ ----------

    /**
     * Tạo tài khoản CONTACT nếu mã khớp một lời mời gửi tới số này, rồi gắn vào lời mời đó.
     *
     * @param phoneNumber đã chuẩn hoá E.164
     */
    User registerContact(String phoneNumber, String code, String rawPassword);

    /** Các sinh viên mà người liên hệ này đang đứng tên (UC-KC03 / màn hình chính của người liên hệ) */
    List<LinkedStudentResponse> listLinkedStudents(User contact);

    /** Người liên hệ đã có tài khoản chấp nhận thêm một lời mời */
    List<LinkedStudentResponse> acceptInvitation(User contact, String code);
}
