package com.se100.se100backend.service.impl;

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
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static java.time.temporal.ChronoUnit.SECONDS;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ContactInvitationServiceImplTest {

    private static final String PHONE = "+84912345678";

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private EmergencyContactRepository contactRepository;
    private ContactVerificationRepository verificationRepository;
    private StudentRepository studentRepository;
    private UserRepository userRepository;
    private ConsentHistoryRepository consentHistoryRepository;
    private SystemLogService systemLogService;
    private ContactInvitationServiceImpl service;

    private final User studentUser = User.builder().userId(10).username("sv01").role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();
    private final Student student = Student.builder().studentId(10).fullName("Trần Thị B").phoneNumber("0987654321").build();
    private final List<ContactVerification> savedCodes = new ArrayList<>();

    @BeforeEach
    void setUp() {
        contactRepository = mock(EmergencyContactRepository.class);
        verificationRepository = mock(ContactVerificationRepository.class);
        studentRepository = mock(StudentRepository.class);
        userRepository = mock(UserRepository.class);
        consentHistoryRepository = mock(ConsentHistoryRepository.class);
        systemLogService = mock(SystemLogService.class);
        service = new ContactInvitationServiceImpl(contactRepository, verificationRepository, studentRepository,
                userRepository, consentHistoryRepository, passwordEncoder, systemLogService, 72, 15, 5);

        when(studentRepository.findById(10)).thenReturn(Optional.of(student));
        when(contactRepository.findActiveByStudentId(10)).thenReturn(List.of());
        when(contactRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            EmergencyContact contact = invocation.getArgument(0);
            contact.setContactId(5);
            contact.setCreatedAt(LocalDateTime.now());
            return contact;
        });
        when(verificationRepository.save(any())).thenAnswer(invocation -> {
            savedCodes.add(invocation.getArgument(0));
            return invocation.getArgument(0);
        });
    }

    private CreateContactInvitationRequest request(String phone, int priority) {
        return CreateContactInvitationRequest.builder()
                .fullName(" Trần Văn C ").phoneNumber(phone).relationship("Bố").priority(priority).build();
    }

    private EmergencyContact invitation(int id, String phone, int priority, LocalDateTime createdAt, User user) {
        EmergencyContact contact = EmergencyContact.builder().contactId(id).student(student).phoneNumber(phone)
                .priority(priority).fullName("Người " + id).user(user).isVerified(user != null).build();
        contact.setCreatedAt(createdAt);
        return contact;
    }

    private ContactVerification usableCode(EmergencyContact contact, String code, int attempts) {
        return ContactVerification.builder().contact(contact).phoneNumber(contact.getPhoneNumber())
                .codeHash(passwordEncoder.encode(code)).attempts(attempts)
                .expiresAt(LocalDateTime.now().plusMinutes(10)).build();
    }

    private void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(expected);
    }

    // ------------------------------------------------------------------ Tạo lời mời

    @Test
    void invite_createsPendingInvitationWithSixDigitCodeShownOnce() {
        InvitationCodeResponse response = service.invite(studentUser, request("0912 345 678", 1));

        ArgumentCaptor<EmergencyContact> saved = ArgumentCaptor.forClass(EmergencyContact.class);
        verify(contactRepository).saveAndFlush(saved.capture());
        EmergencyContact contact = saved.getValue();
        assertThat(contact.getPhoneNumber()).isEqualTo(PHONE);
        assertThat(contact.getFullName()).isEqualTo("Trần Văn C");
        assertThat(contact.getUser()).isNull();
        assertThat(contact.getIsVerified()).isFalse();
        assertThat(contact.getAlertPermission()).isFalse();

        assertThat(response.getCode()).matches("\\d{6}");
        assertThat(response.getCodeExpiresAt()).isCloseTo(LocalDateTime.now().plusMinutes(15), within(5, SECONDS));
        assertThat(response.getInvitation().getStatus()).isEqualTo(InvitationStatus.PENDING);
        assertThat(response.getInvitation().getExpiresAt()).isCloseTo(LocalDateTime.now().plusHours(72), within(5, SECONDS));

        // DB chỉ giữ hash của mã
        assertThat(savedCodes).singleElement().satisfies(code -> {
            assertThat(code.getCodeHash()).isNotEqualTo(response.getCode());
            assertThat(passwordEncoder.matches(response.getCode(), code.getCodeHash())).isTrue();
            assertThat(code.getPhoneNumber()).isEqualTo(PHONE);
        });
        verify(contactRepository).softDeleteExpiredInvitations(eq(10), any(), any());
        verify(systemLogService).log(studentUser, ContactInvitationServiceImpl.ACTION_INVITE, "Emergency_Contacts", 5,
                LogResult.SUCCESS, null);
    }

    @Test
    void invite_rejectsInvalidAndOwnPhone() {
        assertError(() -> service.invite(studentUser, request("abc", 1)), ErrorCode.PHONE_INVALID);
        assertError(() -> service.invite(studentUser, request("+84987654321", 1)), ErrorCode.CONTACT_SELF_INVITE);
        verify(contactRepository, never()).saveAndFlush(any());
    }

    @Test
    void invite_enforcesLimitDuplicatePhoneAndPriority() {
        LocalDateTime now = LocalDateTime.now();
        EmergencyContact first = invitation(1, PHONE, 1, now, null);
        when(contactRepository.findActiveByStudentId(10)).thenReturn(List.of(first));

        assertError(() -> service.invite(studentUser, request("0912345678", 2)), ErrorCode.CONTACT_ALREADY_INVITED);
        assertError(() -> service.invite(studentUser, request("0911111111", 1)), ErrorCode.CONTACT_PRIORITY_TAKEN);

        when(contactRepository.findActiveByStudentId(10))
                .thenReturn(List.of(first, invitation(2, "+84911111111", 2, now, studentUser)));
        assertError(() -> service.invite(studentUser, request("0922222222", 2)), ErrorCode.CONTACT_MAX_LIMIT);
    }

    // ------------------------------------------------------------------ Mã mới / thu hồi

    @Test
    void regenerateCode_expiresOldCodesAndCapsAtInvitationExpiry() {
        // Lời mời còn 5 phút -> mã mới không được sống quá hạn lời mời
        EmergencyContact contact = invitation(5, PHONE, 1, LocalDateTime.now().minusHours(72).plusMinutes(5), null);
        when(contactRepository.findById(5)).thenReturn(Optional.of(contact));

        InvitationCodeResponse response = service.regenerateCode(studentUser, 5);

        verify(verificationRepository).expireActiveCodes(eq(5), any());
        assertThat(response.getCodeExpiresAt()).isEqualTo(response.getInvitation().getExpiresAt());
    }

    @Test
    void regenerateCode_rejectsOtherStudentsAcceptedAndExpiredInvitations() {
        Student other = Student.builder().studentId(99).build();
        EmergencyContact foreign = invitation(6, PHONE, 1, LocalDateTime.now(), null);
        foreign.setStudent(other);
        when(contactRepository.findById(6)).thenReturn(Optional.of(foreign));
        assertError(() -> service.regenerateCode(studentUser, 6), ErrorCode.CONTACT_NOT_FOUND);

        when(contactRepository.findById(7)).thenReturn(Optional.of(invitation(7, PHONE, 1, LocalDateTime.now(), User.builder().userId(30).build())));
        assertError(() -> service.regenerateCode(studentUser, 7), ErrorCode.INVITATION_NOT_PENDING);

        when(contactRepository.findById(8)).thenReturn(Optional.of(invitation(8, PHONE, 1, LocalDateTime.now().minusHours(73), null)));
        assertError(() -> service.regenerateCode(studentUser, 8), ErrorCode.INVITATION_NOT_PENDING);
    }

    @Test
    void revoke_softDeletesPendingInvitationAndItsCodes() {
        EmergencyContact contact = invitation(5, PHONE, 1, LocalDateTime.now(), null);
        when(contactRepository.findById(5)).thenReturn(Optional.of(contact));

        service.revoke(studentUser, 5);

        assertThat(contact.getDeletedAt()).isNotNull();
        verify(verificationRepository).expireActiveCodes(eq(5), any());
    }

    @Test
    void listForStudent_derivesStatus() {
        LocalDateTime now = LocalDateTime.now();
        when(contactRepository.findActiveByStudentId(10)).thenReturn(List.of(
                invitation(1, PHONE, 1, now.minusHours(1), null),
                invitation(2, "+84911111111", 2, now.minusDays(10), User.builder().userId(30).build())));

        List<ContactInvitationResponse> list = service.listForStudent(studentUser);

        assertThat(list).extracting(ContactInvitationResponse::getStatus)
                .containsExactly(InvitationStatus.PENDING, InvitationStatus.ACCEPTED);
        assertThat(list.get(1).getExpiresAt()).isNull();

        when(contactRepository.findActiveByStudentId(10)).thenReturn(List.of(invitation(3, PHONE, 1, now.minusHours(80), null)));
        assertThat(service.listForStudent(studentUser)).extracting(ContactInvitationResponse::getStatus)
                .containsExactly(InvitationStatus.EXPIRED);
    }

    // ------------------------------------------------------------------ Đăng ký / chấp nhận

    @Test
    void registerContact_withCorrectCodeCreatesAccountAndLinksInvitation() {
        EmergencyContact contact = invitation(5, PHONE, 1, LocalDateTime.now(), null);
        ContactVerification code = usableCode(contact, "123456", 0);
        when(verificationRepository.lockUsableCodes(eq(PHONE), any(), any())).thenReturn(List.of(code));
        when(userRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        User user = service.registerContact(PHONE, "123456", "Secret123");

        assertThat(user.getUsername()).isEqualTo(PHONE);
        assertThat(user.getRole()).isEqualTo(UserRole.CONTACT);
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(passwordEncoder.matches("Secret123", user.getPasswordHash())).isTrue();
        assertThat(contact.getUser()).isSameAs(user);
        assertThat(contact.getIsVerified()).isTrue();
        assertThat(contact.getAlertPermission()).isFalse();
        assertThat(code.getVerifiedAt()).isNotNull();
        verify(verificationRepository).saveAndFlush(code);
        // Không ghi log với tài khoản chưa commit (tránh treo do REQUIRES_NEW)
        verifyNoInteractions(systemLogService);
    }

    @Test
    void registerContact_existingAccountIsRejectedWithoutBurningAttempts() {
        when(userRepository.existsByUsername(PHONE)).thenReturn(true);

        assertError(() -> service.registerContact(PHONE, "123456", "Secret123"), ErrorCode.PHONE_ALREADY_REGISTERED);
        verify(verificationRepository, never()).lockUsableCodes(any(), any(), any());
    }

    @Test
    void registerContact_wrongCodeCountsAttemptsAndBurnsCodeAtLimit() {
        EmergencyContact contact = invitation(5, PHONE, 1, LocalDateTime.now(), null);
        ContactVerification fresh = usableCode(contact, "123456", 0);
        ContactVerification almostBurned = usableCode(contact, "654321", 4);
        when(verificationRepository.lockUsableCodes(eq(PHONE), any(), any())).thenReturn(List.of(fresh, almostBurned));

        assertError(() -> service.registerContact(PHONE, "000000", "Secret123"), ErrorCode.OTP_INVALID_OR_EXPIRED);

        assertThat(fresh.getAttempts()).isEqualTo(1);
        assertThat(fresh.getExpiresAt()).isAfter(LocalDateTime.now());
        assertThat(almostBurned.getAttempts()).isEqualTo(5);
        assertThat(almostBurned.getExpiresAt()).isBeforeOrEqualTo(LocalDateTime.now());
        assertThat(contact.getUser()).isNull();
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void registerContact_noInvitationLooksLikeWrongCode() {
        when(verificationRepository.lockUsableCodes(eq(PHONE), any(), any())).thenReturn(List.of());

        assertError(() -> service.registerContact(PHONE, "123456", "Secret123"), ErrorCode.OTP_INVALID_OR_EXPIRED);
    }

    @Test
    void registerContact_onlyConsidersInvitationsWithinTtl() {
        when(verificationRepository.lockUsableCodes(eq(PHONE), any(), any())).thenReturn(List.of());
        ArgumentCaptor<LocalDateTime> invitedAfter = ArgumentCaptor.forClass(LocalDateTime.class);

        assertError(() -> service.registerContact(PHONE, "123456", "Secret123"), ErrorCode.OTP_INVALID_OR_EXPIRED);

        verify(verificationRepository).lockUsableCodes(eq(PHONE), any(), invitedAfter.capture());
        assertThat(Duration.between(invitedAfter.getValue(), LocalDateTime.now()).toHours()).isEqualTo(72);
    }

    @Test
    void acceptInvitation_linksExistingContactAccount() {
        User contactUser = User.builder().userId(30).username(PHONE).role(UserRole.CONTACT).status(UserStatus.ACTIVE).build();
        EmergencyContact contact = invitation(5, PHONE, 2, LocalDateTime.now(), null);
        ContactVerification code = usableCode(contact, "123456", 0);
        when(verificationRepository.lockUsableCodes(eq(PHONE), any(), any())).thenReturn(List.of(code));
        when(userRepository.getReferenceById(30)).thenReturn(contactUser);
        when(contactRepository.findActiveByUserId(30)).thenReturn(List.of(contact));

        assertThat(service.acceptInvitation(contactUser, "123456")).singleElement()
                .satisfies(link -> assertThat(link.getStudentFullName()).isEqualTo("Trần Thị B"));
        assertThat(contact.getUser()).isSameAs(contactUser);
        assertThat(contact.getIsVerified()).isTrue();

        InOrder inOrder = inOrder(verificationRepository, contactRepository, systemLogService);
        inOrder.verify(verificationRepository).saveAndFlush(code);
        inOrder.verify(contactRepository).saveAndFlush(contact);
        inOrder.verify(systemLogService).log(contactUser, ContactInvitationServiceImpl.ACTION_ACCEPT, "Emergency_Contacts", 5,
                LogResult.SUCCESS, null);
    }

    // ------------------------------------------------------------------ Bật SOS ngay lúc mời (lỗi #1)

    @Test
    void invite_storesSosChoiceButDoesNotGrantBeforeVerification() {
        CreateContactInvitationRequest withSos = request("0912345678", 1);
        withSos.setAllowSosAlert(true);

        service.invite(studentUser, withSos);

        ArgumentCaptor<EmergencyContact> saved = ArgumentCaptor.forClass(EmergencyContact.class);
        verify(contactRepository).saveAndFlush(saved.capture());
        // Lưu lựa chọn, nhưng FR-06: chưa xác minh thì quyền chưa có hiệu lực
        assertThat(saved.getValue().getAlertPermission()).isTrue();
        assertThat(saved.getValue().hasEffectiveAlertPermission()).isFalse();
        verifyNoInteractions(consentHistoryRepository);
    }

    @Test
    void invite_withoutSosChoiceDefaultsToOff() {
        service.invite(studentUser, request("0912345678", 1));

        ArgumentCaptor<EmergencyContact> saved = ArgumentCaptor.forClass(EmergencyContact.class);
        verify(contactRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getAlertPermission()).isFalse();
    }

    @Test
    void registerContact_grantsSosChosenAtInviteAndRecordsConsent() {
        EmergencyContact contact = invitation(5, PHONE, 1, LocalDateTime.now(), null);
        contact.setAlertPermission(true);
        when(verificationRepository.lockUsableCodes(eq(PHONE), any(), any())).thenReturn(List.of(usableCode(contact, "123456", 0)));
        when(userRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.getReferenceById(10)).thenReturn(studentUser);

        service.registerContact(PHONE, "123456", "Secret123");

        assertThat(contact.getIsVerified()).isTrue();
        assertThat(contact.hasEffectiveAlertPermission()).isTrue();
        ArgumentCaptor<ConsentHistory> consent = ArgumentCaptor.forClass(ConsentHistory.class);
        verify(consentHistoryRepository).save(consent.capture());
        assertThat(consent.getValue().getContact()).isSameAs(contact);
        assertThat(consent.getValue().getStudent()).isSameAs(student);
        assertThat(consent.getValue().getAction()).isEqualTo(ConsentAction.GRANTED);
        assertThat(consent.getValue().getActionBy()).isSameAs(studentUser);
    }

    @Test
    void acceptInvitation_grantsSosChosenAtInvite() {
        User contactUser = User.builder().userId(30).username(PHONE).role(UserRole.CONTACT).status(UserStatus.ACTIVE).build();
        EmergencyContact contact = invitation(5, PHONE, 2, LocalDateTime.now(), null);
        contact.setAlertPermission(true);
        when(verificationRepository.lockUsableCodes(eq(PHONE), any(), any())).thenReturn(List.of(usableCode(contact, "123456", 0)));
        when(userRepository.getReferenceById(30)).thenReturn(contactUser);
        when(userRepository.getReferenceById(10)).thenReturn(studentUser);
        when(contactRepository.findActiveByUserId(30)).thenReturn(List.of(contact));

        service.acceptInvitation(contactUser, "123456");

        assertThat(contact.hasEffectiveAlertPermission()).isTrue();
        verify(consentHistoryRepository).save(any(ConsentHistory.class));
    }

    @Test
    void registerContact_withoutSosChoiceKeepsPermissionOffAndNoConsentRecord() {
        EmergencyContact contact = invitation(5, PHONE, 1, LocalDateTime.now(), null);
        when(verificationRepository.lockUsableCodes(eq(PHONE), any(), any())).thenReturn(List.of(usableCode(contact, "123456", 0)));
        when(userRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.registerContact(PHONE, "123456", "Secret123");

        assertThat(contact.getAlertPermission()).isFalse();
        verifyNoInteractions(consentHistoryRepository);
    }
}
