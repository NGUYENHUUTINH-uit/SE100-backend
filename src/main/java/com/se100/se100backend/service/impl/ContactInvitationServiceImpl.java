package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.LinkedStudentResponse;
import com.se100.se100backend.dto.contact.ContactInvitationResponse;
import com.se100.se100backend.dto.contact.CreateContactInvitationRequest;
import com.se100.se100backend.dto.contact.InvitationCodeResponse;
import com.se100.se100backend.entity.ConsentHistory;
import com.se100.se100backend.entity.ContactVerification;
import com.se100.se100backend.entity.EmergencyContact;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ConsentAction;
import com.se100.se100backend.enums.InvitationStatus;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.ConsentHistoryRepository;
import com.se100.se100backend.repository.ContactVerificationRepository;
import com.se100.se100backend.repository.EmergencyContactRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.service.ContactInvitationService;
import com.se100.se100backend.service.SystemLogService;
import com.se100.se100backend.util.PhoneNumberNormalizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
public class ContactInvitationServiceImpl implements ContactInvitationService {

    static final String ACTION_INVITE = "CONTACT_INVITE";
    static final String ACTION_NEW_CODE = "CONTACT_INVITE_NEW_CODE";
    static final String ACTION_REVOKE = "CONTACT_INVITE_REVOKE";
    static final String ACTION_ACCEPT = "CONTACT_INVITE_ACCEPT";

    private static final String TARGET = "Emergency_Contacts";
    private static final int MAX_CONTACTS = 2; // BR-01
    private static final SecureRandom RANDOM = new SecureRandom();

    private final EmergencyContactRepository contactRepository;
    private final ContactVerificationRepository verificationRepository;
    private final StudentRepository studentRepository;
    private final UserRepository userRepository;
    private final ConsentHistoryRepository consentHistoryRepository;
    private final PasswordEncoder passwordEncoder;
    private final SystemLogService systemLogService;
    private final Duration invitationTtl;
    private final Duration codeTtl;
    private final int maxAttempts;

    public ContactInvitationServiceImpl(EmergencyContactRepository contactRepository,
                                        ContactVerificationRepository verificationRepository,
                                        StudentRepository studentRepository,
                                        UserRepository userRepository,
                                        ConsentHistoryRepository consentHistoryRepository,
                                        PasswordEncoder passwordEncoder,
                                        SystemLogService systemLogService,
                                        @Value("${app.contact-invitation.ttl-hours:72}") long ttlHours,
                                        @Value("${app.contact-invitation.code-ttl-minutes:15}") long codeTtlMinutes,
                                        @Value("${app.contact-invitation.max-attempts:5}") int maxAttempts) {
        this.contactRepository = contactRepository;
        this.verificationRepository = verificationRepository;
        this.studentRepository = studentRepository;
        this.userRepository = userRepository;
        this.consentHistoryRepository = consentHistoryRepository;
        this.passwordEncoder = passwordEncoder;
        this.systemLogService = systemLogService;
        this.invitationTtl = Duration.ofHours(ttlHours);
        this.codeTtl = Duration.ofMinutes(codeTtlMinutes);
        this.maxAttempts = maxAttempts;
    }

    // ------------------------------------------------------------------ Phía sinh viên

    @Override
    @Transactional(readOnly = true)
    public List<ContactInvitationResponse> listForStudent(User student) {
        LocalDateTime now = LocalDateTime.now();
        return contactRepository.findActiveByStudentId(student.getUserId()).stream()
                .map(contact -> toResponse(contact, now))
                .toList();
    }

    @Override
    @Transactional
    public InvitationCodeResponse invite(User studentUser, CreateContactInvitationRequest request) {
        Student student = studentRepository.findById(studentUser.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        String phone = PhoneNumberNormalizer.normalize(request.getPhoneNumber())
                .orElseThrow(() -> new AppException(ErrorCode.PHONE_INVALID));
        if (PhoneNumberNormalizer.normalize(student.getPhoneNumber()).filter(phone::equals).isPresent()) {
            throw new AppException(ErrorCode.CONTACT_SELF_INVITE);
        }

        LocalDateTime now = LocalDateTime.now();
        contactRepository.softDeleteExpiredInvitations(student.getStudentId(), now.minus(invitationTtl), now);

        List<EmergencyContact> current = contactRepository.findActiveByStudentId(student.getStudentId());
        // Kiểm tra giới hạn trước: khi đã đủ 2 thì mọi ưu tiên đều trùng, thông báo "tối đa 2" rõ hơn
        if (current.size() >= MAX_CONTACTS) {
            throw new AppException(ErrorCode.CONTACT_MAX_LIMIT);
        }
        if (current.stream().anyMatch(contact -> phone.equals(contact.getPhoneNumber()))) {
            throw new AppException(ErrorCode.CONTACT_ALREADY_INVITED);
        }
        if (current.stream().anyMatch(contact -> request.getPriority().equals(contact.getPriority()))) {
            throw new AppException(ErrorCode.CONTACT_PRIORITY_TAKEN);
        }

        EmergencyContact contact;
        try {
            contact = contactRepository.saveAndFlush(EmergencyContact.builder()
                    .student(student)
                    .priority(request.getPriority())
                    .fullName(request.getFullName().trim())
                    .relationship(request.getRelationship())
                    .phoneNumber(phone)
                    // Lưu lựa chọn SOS lúc mời; chỉ có hiệu lực khi người liên hệ xác minh (FR-06)
                    .alertPermission(Boolean.TRUE.equals(request.getAllowSosAlert()))
                    .build());
        } catch (DataIntegrityViolationException ex) {
            // Hai lời mời gửi cùng lúc: partial unique index (V4) chặn trùng ưu tiên / số điện thoại
            throw new AppException(ErrorCode.CONTACT_PRIORITY_TAKEN);
        }

        InvitationCodeResponse response = issueCode(contact, now);
        systemLogService.log(studentUser, ACTION_INVITE, TARGET, contact.getContactId(), LogResult.SUCCESS, null);
        return response;
    }

    @Override
    @Transactional
    public InvitationCodeResponse regenerateCode(User student, Integer contactId) {
        LocalDateTime now = LocalDateTime.now();
        EmergencyContact contact = findPendingInvitationOfStudent(student, contactId, now);
        InvitationCodeResponse response = issueCode(contact, now);
        systemLogService.log(student, ACTION_NEW_CODE, TARGET, contactId, LogResult.SUCCESS, null);
        return response;
    }

    @Override
    @Transactional
    public void revoke(User student, Integer contactId) {
        LocalDateTime now = LocalDateTime.now();
        EmergencyContact contact = findPendingInvitationOfStudent(student, contactId, now);
        contact.setDeletedAt(now);
        verificationRepository.expireActiveCodes(contactId, now);
        systemLogService.log(student, ACTION_REVOKE, TARGET, contactId, LogResult.SUCCESS, null);
    }

    // ------------------------------------------------------------------ Phía người liên hệ

    // noRollbackFor: số lần nhập sai phải được lưu lại dù request báo lỗi
    @Override
    @Transactional(noRollbackFor = AppException.class)
    public User registerContact(String phoneNumber, String code, String rawPassword) {
        if (userRepository.existsByUsername(phoneNumber)) {
            throw new AppException(ErrorCode.PHONE_ALREADY_REGISTERED);
        }
        EmergencyContact invitation = redeem(phoneNumber, code);

        // Username = số E.164 được mời. ACTIVE ngay vì sinh viên đã bảo lãnh qua lời mời
        // Trùng username do đăng ký song song: DataIntegrityViolationException làm rollback cả giao dịch
        User user = userRepository.saveAndFlush(User.builder()
                .username(phoneNumber)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .role(UserRole.CONTACT)
                .status(UserStatus.ACTIVE)
                .build());
        link(invitation, user);
        return user;
    }

    @Override
    @Transactional(noRollbackFor = AppException.class)
    public List<LinkedStudentResponse> acceptInvitation(User contactUser, String code) {
        EmergencyContact invitation = redeem(contactUser.getUsername(), code);
        link(invitation, userRepository.getReferenceById(contactUser.getUserId()));
        contactRepository.saveAndFlush(invitation);
        // Chỉ ghi log sau khi Emergency_Contacts đã lưu & vượt qua trigger fn_contact_rules()
        systemLogService.log(contactUser, ACTION_ACCEPT, TARGET, invitation.getContactId(), LogResult.SUCCESS, null);

        return contactRepository.findActiveByUserId(contactUser.getUserId()).stream()
                .map(LinkedStudentResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<LinkedStudentResponse> listLinkedStudents(User contactUser) {
        return contactRepository.findActiveByUserId(contactUser.getUserId()).stream()
                .map(LinkedStudentResponse::from)
                .toList();
    }

    // ------------------------------------------------------------------ Hỗ trợ

    /**
     * Tìm lời mời gửi tới số này có mã khớp. Sai mã thì tăng số lần sai của mọi mã còn hiệu lực
     * cho số này (chống dò mã), đủ ngưỡng thì hủy mã. Mọi trường hợp thất bại trả cùng một lỗi.
     */
    private EmergencyContact redeem(String phoneNumber, String code) {
        LocalDateTime now = LocalDateTime.now();
        List<ContactVerification> usable = verificationRepository.lockUsableCodes(phoneNumber, now, now.minus(invitationTtl));

        for (ContactVerification verification : usable) {
            if (passwordEncoder.matches(code, verification.getCodeHash())) {
                verification.setVerifiedAt(now);
                verificationRepository.saveAndFlush(verification);
                return verification.getContact();
            }
        }
        for (ContactVerification verification : usable) {
            verification.setAttempts(verification.getAttempts() + 1);
            if (verification.getAttempts() >= maxAttempts) {
                verification.setExpiresAt(now);
            }
        }
        throw new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED);
    }

    /**
     * Không ghi System_Logs ở đây: log chạy transaction riêng (REQUIRES_NEW), nếu tham chiếu tới
     * tài khoản vừa tạo chưa commit thì PostgreSQL bắt nó chờ transaction này -> treo. Caller tự ghi sau.
     */
    private void link(EmergencyContact invitation, User user) {
        invitation.setUser(user);
        invitation.setIsVerified(true);
        // Lúc mời sinh viên đã chọn "cho phép nhận SOS": tới giờ người liên hệ xác minh xong thì quyền
        // mới có hiệu lực (FR-06), ghi lịch sử đồng ý tại thời điểm này. Không chọn thì vẫn tắt (FR-08)
        if (Boolean.TRUE.equals(invitation.getAlertPermission())) {
            Student student = invitation.getStudent();
            consentHistoryRepository.save(ConsentHistory.builder()
                    .contact(invitation)
                    .student(student)
                    .action(ConsentAction.GRANTED)
                    // Người đồng ý là sinh viên (chọn lúc mời); Students dùng chung khóa với Users
                    .actionBy(userRepository.getReferenceById(student.getStudentId()))
                    .build());
        }
    }

    private EmergencyContact findPendingInvitationOfStudent(User student, Integer contactId, LocalDateTime now) {
        EmergencyContact contact = contactRepository.findById(contactId)
                .filter(found -> found.getDeletedAt() == null)
                .filter(found -> Objects.equals(found.getStudent().getStudentId(), student.getUserId()))
                .orElseThrow(() -> new AppException(ErrorCode.CONTACT_NOT_FOUND));
        if (statusOf(contact, now) != InvitationStatus.PENDING) {
            throw new AppException(ErrorCode.INVITATION_NOT_PENDING);
        }
        return contact;
    }

    /** Mã mới thay thế mã cũ; hết hạn sau codeTtl nhưng không vượt quá hạn của lời mời */
    private InvitationCodeResponse issueCode(EmergencyContact contact, LocalDateTime now) {
        verificationRepository.expireActiveCodes(contact.getContactId(), now);

        String code = "%06d".formatted(RANDOM.nextInt(1_000_000));
        LocalDateTime invitationExpiresAt = invitationExpiresAt(contact);
        LocalDateTime codeExpiresAt = now.plus(codeTtl);
        if (codeExpiresAt.isAfter(invitationExpiresAt)) {
            codeExpiresAt = invitationExpiresAt;
        }

        verificationRepository.save(ContactVerification.builder()
                .contact(contact)
                .phoneNumber(contact.getPhoneNumber())
                .codeHash(passwordEncoder.encode(code))
                .expiresAt(codeExpiresAt)
                .build());

        return InvitationCodeResponse.builder()
                .invitation(toResponse(contact, now))
                .code(code)
                .codeExpiresAt(codeExpiresAt)
                .build();
    }

    private LocalDateTime invitationExpiresAt(EmergencyContact contact) {
        return contact.getCreatedAt().plus(invitationTtl);
    }

    private InvitationStatus statusOf(EmergencyContact contact, LocalDateTime now) {
        if (contact.isAccepted()) {
            return InvitationStatus.ACCEPTED;
        }
        return invitationExpiresAt(contact).isAfter(now) ? InvitationStatus.PENDING : InvitationStatus.EXPIRED;
    }

    private ContactInvitationResponse toResponse(EmergencyContact contact, LocalDateTime now) {
        InvitationStatus status = statusOf(contact, now);
        return ContactInvitationResponse.builder()
                .contactId(contact.getContactId())
                .fullName(contact.getFullName())
                .phoneNumber(contact.getPhoneNumber())
                .relationship(contact.getRelationship())
                .priority(contact.getPriority())
                .status(status)
                .invitedAt(contact.getCreatedAt())
                .expiresAt(status == InvitationStatus.ACCEPTED ? null : invitationExpiresAt(contact))
                .isVerified(contact.getIsVerified())
                // Lời mời chưa xác minh thì chưa nhận cảnh báo: hiện quyền đang có hiệu lực
                .alertPermission(contact.hasEffectiveAlertPermission())
                .build();
    }
}
