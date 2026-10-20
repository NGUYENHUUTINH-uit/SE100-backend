package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.*;
import com.se100.se100backend.entity.EmergencyContact;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.StudentConsent;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.*;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.security.JwtTokenProvider;
import com.se100.se100backend.service.DeviceTokenService;
import com.se100.se100backend.service.PhoneVerificationService;
import com.se100.se100backend.service.RefreshTokenService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Luồng đăng nhập sinh viên, đăng nhập và đăng ký người liên hệ.
 */
class StudentContactAuthTest {

    private static final String PASSWORD = "Secret123";
    private static final String PHONE = "+84912345678";

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private UserRepository userRepository;
    private StudentRepository studentRepository;
    private StudentConsentRepository studentConsentRepository;
    private EmergencyContactRepository emergencyContactRepository;
    private RefreshTokenService refreshTokenService;
    private SystemLogService systemLogService;
    private DeviceTokenService deviceTokenService;
    private PhoneVerificationService phoneVerificationService;
    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        studentRepository = mock(StudentRepository.class);
        studentConsentRepository = mock(StudentConsentRepository.class);
        emergencyContactRepository = mock(EmergencyContactRepository.class);
        refreshTokenService = mock(RefreshTokenService.class);
        systemLogService = mock(SystemLogService.class);
        deviceTokenService = mock(DeviceTokenService.class);
        phoneVerificationService = mock(PhoneVerificationService.class);

        JwtTokenProvider tokenProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(tokenProvider, "jwtSecret", "test-secret-key-that-is-long-enough-for-hs256-signing!!");
        ReflectionTestUtils.setField(tokenProvider, "jwtExpiration", 900_000L);

        authService = new AuthServiceImpl(userRepository, mock(CounselorRepository.class), studentRepository,
                studentConsentRepository, emergencyContactRepository, passwordEncoder, tokenProvider,
                refreshTokenService, systemLogService, deviceTokenService, phoneVerificationService);
        authService.initDummyHash();

        when(refreshTokenService.create(any())).thenReturn("refresh-token");
    }

    // ---------------------------------------------------------------- Sinh viên

    private Student student(UserRole role, UserStatus status) {
        User user = User.builder().userId(10).username("sv01").passwordHash(passwordEncoder.encode(PASSWORD))
                .role(role).status(status).build();
        Student student = Student.builder().studentId(10).user(user).studentCode("22520001")
                .fullName("Trần Thị B").email("22520001@gm.uit.edu.vn").isEmailVerified(true).build();
        when(studentRepository.findActiveByStudentCode("22520001")).thenReturn(Optional.of(student));
        when(studentRepository.findActiveByEmail("22520001@gm.uit.edu.vn")).thenReturn(Optional.of(student));
        when(studentRepository.findById(10)).thenReturn(Optional.of(student));
        return student;
    }

    private StudentLoginRequest studentRequest(String identifier, String password) {
        return StudentLoginRequest.builder().identifier(identifier).password(password).build();
    }

    private StudentConsent consent(ConsentScope scope, ConsentAction action) {
        return StudentConsent.builder().scopeType(scope).action(action).consentedAt(LocalDateTime.now()).build();
    }

    @Test
    void studentLogin_acceptsStudentCodeOrEmail() {
        student(UserRole.STUDENT, UserStatus.ACTIVE);

        assertThat(authService.studentLogin(studentRequest(" 22520001 ", PASSWORD)).getFullName()).isEqualTo("Trần Thị B");
        assertThat(authService.studentLogin(studentRequest("22520001@gm.uit.edu.vn", PASSWORD)).getRole())
                .isEqualTo(UserRole.STUDENT);
        verify(systemLogService, times(2)).log(any(), eq(AuthServiceImpl.ACTION_STUDENT_LOGIN), eq(LogResult.SUCCESS));
    }

    @Test
    void studentLogin_reportsMissingConsentsUsingLatestRecordPerScope() {
        student(UserRole.STUDENT, UserStatus.ACTIVE);
        // Mới nhất trước: WORKING_HOURS vừa bị thu hồi, PROFILE_VIEWERS chưa từng có bản ghi
        when(studentConsentRepository.findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(10)).thenReturn(List.of(
                consent(ConsentScope.WORKING_HOURS, ConsentAction.REVOKED),
                consent(ConsentScope.DATA_PURPOSE, ConsentAction.GRANTED),
                consent(ConsentScope.WORKING_HOURS, ConsentAction.GRANTED),
                consent(ConsentScope.ALERT_CONDITIONS, ConsentAction.GRANTED)));

        LoginResponse response = authService.studentLogin(studentRequest("22520001", PASSWORD));

        assertThat(response.getEmailVerified()).isTrue();
        assertThat(response.getMissingConsents())
                .containsExactlyInAnyOrder(ConsentScope.WORKING_HOURS, ConsentScope.PROFILE_VIEWERS);
    }

    @Test
    void studentLogin_unknownIdentifierAndWrongPasswordReturnSameError() {
        student(UserRole.STUDENT, UserStatus.ACTIVE);
        when(studentRepository.findActiveByStudentCode("99999999")).thenReturn(Optional.empty());

        assertError(() -> authService.studentLogin(studentRequest("99999999", PASSWORD)), ErrorCode.INVALID_CREDENTIALS);
        assertError(() -> authService.studentLogin(studentRequest("22520001", "WrongPass1")), ErrorCode.INVALID_CREDENTIALS);
    }

    @Test
    void studentLogin_rejectsLockedAndSoftDeletedUser() {
        Student student = student(UserRole.STUDENT, UserStatus.LOCKED);
        assertError(() -> authService.studentLogin(studentRequest("22520001", PASSWORD)), ErrorCode.ACCOUNT_LOCKED);

        student.getUser().setStatus(UserStatus.ACTIVE);
        student.getUser().setDeletedAt(LocalDateTime.now());
        assertError(() -> authService.studentLogin(studentRequest("22520001", PASSWORD)), ErrorCode.INVALID_CREDENTIALS);
    }

    @Test
    void studentLogin_registersDeviceAndRequiresPlatform() {
        Student student = student(UserRole.STUDENT, UserStatus.ACTIVE);
        StudentLoginRequest request = studentRequest("22520001", PASSWORD);
        request.setFcmToken("fcm-abc");

        assertError(() -> authService.studentLogin(request), ErrorCode.INVALID_REQUEST);
        verify(deviceTokenService, never()).register(any(), any(), any());

        request.setPlatform(DevicePlatform.ANDROID);
        authService.studentLogin(request);
        verify(deviceTokenService).register(student.getUser(), "fcm-abc", DevicePlatform.ANDROID);
    }

    // ---------------------------------------------------------------- Người liên hệ

    private User contactUser(UserStatus status) {
        User user = User.builder().userId(20).username(PHONE).passwordHash(passwordEncoder.encode(PASSWORD))
                .role(UserRole.CONTACT).status(status).build();
        when(userRepository.findByUsernameAndDeletedAtIsNull(PHONE)).thenReturn(Optional.of(user));
        return user;
    }

    private ContactLoginRequest contactRequest(String phone, String password) {
        return ContactLoginRequest.builder().phoneNumber(phone).password(password).build();
    }

    @Test
    void contactLogin_normalizesPhoneAndReturnsLinkedStudents() {
        contactUser(UserStatus.ACTIVE);
        Student student = Student.builder().studentId(10).fullName("Trần Thị B").build();
        when(emergencyContactRepository.findActiveByUserId(20)).thenReturn(List.of(EmergencyContact.builder()
                .contactId(5).student(student).fullName("Trần Văn C").relationship("Bố").priority(1)
                .isVerified(true).alertPermission(true).build()));

        LoginResponse response = authService.contactLogin(contactRequest("0912 345 678", PASSWORD));

        assertThat(response.getRole()).isEqualTo(UserRole.CONTACT);
        assertThat(response.getFullName()).isEqualTo("Trần Văn C");
        assertThat(response.getLinkedStudents()).singleElement().satisfies(link -> {
            assertThat(link.getStudentFullName()).isEqualTo("Trần Thị B");
            assertThat(link.getRelationship()).isEqualTo("Bố");
            assertThat(link.getAlertPermission()).isTrue();
        });
        assertThat(response.getMissingConsents()).isNull();
    }

    @Test
    void contactLogin_invalidPhoneFormatLooksLikeWrongCredentials() {
        assertError(() -> authService.contactLogin(contactRequest("abc", PASSWORD)), ErrorCode.INVALID_CREDENTIALS);
        verify(userRepository, never()).findByUsernameAndDeletedAtIsNull(anyString());
    }

    @Test
    void contactLogin_rejectsNonContactRole() {
        User staff = contactUser(UserStatus.ACTIVE);
        staff.setRole(UserRole.COUNSELOR);
        assertError(() -> authService.contactLogin(contactRequest(PHONE, PASSWORD)), ErrorCode.CONTACT_ONLY);
    }

    // ---------------------------------------------------------------- Đăng ký người liên hệ

    private ContactRegisterRequest registerRequest(String password, String confirm) {
        return ContactRegisterRequest.builder().firebaseIdToken("firebase-id-token")
                .password(password).confirmPassword(confirm).build();
    }

    @Test
    void registerContact_createsActiveContactWithVerifiedPhoneAsUsername() {
        when(phoneVerificationService.verifyPhoneNumber("firebase-id-token")).thenReturn(PHONE);
        when(userRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setUserId(30);
            return user;
        });

        LoginResponse response = authService.registerContact(registerRequest(PASSWORD, PASSWORD));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo(PHONE);
        assertThat(saved.getValue().getRole()).isEqualTo(UserRole.CONTACT);
        assertThat(saved.getValue().getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(passwordEncoder.matches(PASSWORD, saved.getValue().getPasswordHash())).isTrue();
        assertThat(response.getAccessToken()).isNotBlank();
        assertThat(response.getLinkedStudents()).isEmpty();
        verify(systemLogService).log(saved.getValue(), AuthServiceImpl.ACTION_CONTACT_REGISTER, LogResult.SUCCESS);
    }

    @Test
    void registerContact_rejectsMismatchBeforeCallingFirebase() {
        assertError(() -> authService.registerContact(registerRequest(PASSWORD, "Secret124")),
                ErrorCode.PASSWORD_CONFIRM_MISMATCH);
        verifyNoInteractions(phoneVerificationService);
    }

    @Test
    void registerContact_propagatesFirebaseFailure() {
        when(phoneVerificationService.verifyPhoneNumber(anyString()))
                .thenThrow(new AppException(ErrorCode.PHONE_VERIFICATION_FAILED));

        assertError(() -> authService.registerContact(registerRequest(PASSWORD, PASSWORD)),
                ErrorCode.PHONE_VERIFICATION_FAILED);
        verify(systemLogService).log(null, AuthServiceImpl.ACTION_CONTACT_REGISTER, LogResult.DENIED);
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void registerContact_rejectsAlreadyRegisteredPhoneIncludingRace() {
        when(phoneVerificationService.verifyPhoneNumber(anyString())).thenReturn(PHONE);
        when(userRepository.existsByUsername(PHONE)).thenReturn(true);
        assertError(() -> authService.registerContact(registerRequest(PASSWORD, PASSWORD)),
                ErrorCode.PHONE_ALREADY_REGISTERED);

        when(userRepository.existsByUsername(PHONE)).thenReturn(false);
        when(userRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate"));
        assertError(() -> authService.registerContact(registerRequest(PASSWORD, PASSWORD)),
                ErrorCode.PHONE_ALREADY_REGISTERED);
    }

    // ---------------------------------------------------------------- Logout

    @Test
    void logout_unregistersDeviceTokenOfOwner() {
        User user = contactUser(UserStatus.ACTIVE);
        when(refreshTokenService.revoke("rt")).thenReturn(Optional.of(user));

        authService.logout(RefreshTokenRequest.builder().refreshToken("rt").fcmToken("fcm-abc").build());

        verify(deviceTokenService).unregister(20, "fcm-abc");
    }

    private void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(expected);
    }
}
