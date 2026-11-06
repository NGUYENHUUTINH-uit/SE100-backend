package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.RegisterRequest;
import com.se100.se100backend.entity.EmailVerification;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.StudentRoster;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.EmailVerificationRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.StudentRosterRepository;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.enums.ConsentScope;
import com.se100.se100backend.service.EmailService;
import com.se100.se100backend.service.StudentConsentService;
import com.se100.se100backend.service.StudentRegistrationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class StudentRegistrationServiceImplTest {

    private static final String CODE = "23520101";
    private static final String EMAIL = "23520101@gm.uit.edu.vn";

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private StudentRosterRepository rosterRepository;
    private StudentRepository studentRepository;
    private UserRepository userRepository;
    private EmailVerificationRepository verificationRepository;
    private EmailService emailService;
    private StudentConsentService consentService;
    private static final Set<ConsentScope> ALL = EnumSet.allOf(ConsentScope.class);
    private StudentRegistrationServiceImpl service;

    @BeforeEach
    void setUp() {
        rosterRepository = mock(StudentRosterRepository.class);
        studentRepository = mock(StudentRepository.class);
        userRepository = mock(UserRepository.class);
        verificationRepository = mock(EmailVerificationRepository.class);
        emailService = mock(EmailService.class);
        consentService = mock(StudentConsentService.class);
        PlatformTransactionManager tm = mock(PlatformTransactionManager.class);
        when(tm.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        service = new StudentRegistrationServiceImpl(rosterRepository, studentRepository, userRepository,
                verificationRepository, passwordEncoder, emailService, consentService, tm, 10, 60, 5);

        when(rosterRepository.findByStudentCodeAndSchoolEmailIgnoreCase(CODE, EMAIL))
                .thenReturn(Optional.of(StudentRoster.builder()
                        .studentCode(CODE)
                        .schoolEmail(EMAIL)
                        .fullName("Nguyễn Văn An")
                        .dateOfBirth(LocalDate.of(2005, 2, 10))
                        .gender("Nam")
                        .faculty("Khoa Khoa học Máy tính")
                        .major("Khoa học Máy tính")
                        .admissionYear(2023)
                        .homeAddress("Ký túc xá Khu A ĐHQG-HCM")
                        .build()));
        when(studentRepository.findByStudentCode(anyString())).thenReturn(Optional.empty());
        when(studentRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(verificationRepository.findTopByUserUserIdOrderByCreatedAtDesc(any())).thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any())).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setUserId(50);
            return u;
        });
        when(verificationRepository.save(any())).thenAnswer(inv -> {
            EmailVerification v = inv.getArgument(0);
            v.setVerificationId(7);
            v.setCreatedAt(LocalDateTime.now());
            return v;
        });
    }

    private RegisterRequest request() {
        return RegisterRequest.builder().studentCode(" " + CODE + " ").email(" 23520101@GM.UIT.EDU.VN ").phoneNumber("0912 345 678").build();
    }

    private void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(expected);
    }

    private Student pendingStudent() {
        User user = User.builder().userId(50).username(CODE).passwordHash("x").role(UserRole.STUDENT).status(UserStatus.PENDING).build();
        return Student.builder().studentId(50).user(user).studentCode(CODE).email(EMAIL).isEmailVerified(false).build();
    }

    // ------------------------------------------------------------------ Bước 1: đăng ký + gửi mã

    @Test
    void start_newStudentCreatesPendingAccountAndEmailsCode() {
        StudentRegistrationService.Started started = service.start(request());

        ArgumentCaptor<User> user = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(user.capture());
        assertThat(user.getValue().getUsername()).isEqualTo(CODE);
        assertThat(user.getValue().getStatus()).isEqualTo(UserStatus.PENDING);
        assertThat(user.getValue().getPasswordHash()).startsWith("$2a$"); // mật khẩu tạm ngẫu nhiên, không ai biết

        ArgumentCaptor<Student> student = ArgumentCaptor.forClass(Student.class);
        verify(studentRepository).save(student.capture());
        assertThat(student.getValue().getEmail()).isEqualTo(EMAIL);
        assertThat(student.getValue().getFullName()).isEqualTo("Nguyễn Văn An");
        assertThat(student.getValue().getPhoneNumber()).isEqualTo("+84912345678");
        assertThat(student.getValue().getDateOfBirth()).isEqualTo(LocalDate.of(2005, 2, 10));
        assertThat(student.getValue().getGender()).isEqualTo("Nam");
        assertThat(student.getValue().getFaculty()).isEqualTo("Khoa Khoa học Máy tính");
        assertThat(student.getValue().getMajor()).isEqualTo("Khoa học Máy tính");
        assertThat(student.getValue().getAdmissionYear()).isEqualTo(2023);
        assertThat(student.getValue().getCurrentAddress()).isEqualTo("Ký túc xá Khu A ĐHQG-HCM");
        assertThat(student.getValue().getIsEmailVerified()).isFalse();

        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendRegistrationCode(eq(EMAIL), code.capture(), eq(10));
        ArgumentCaptor<EmailVerification> saved = ArgumentCaptor.forClass(EmailVerification.class);
        verify(verificationRepository).save(saved.capture());
        assertThat(code.getValue()).matches("\\d{6}");
        assertThat(passwordEncoder.matches(code.getValue(), saved.getValue().getCodeHash())).isTrue();
        assertThat(started.response().getEmail()).isEqualTo(EMAIL);
        assertThat(started.response().getResendAvailableAt()).isAfter(LocalDateTime.now().plusSeconds(55));
    }

    @Test
    void start_storesStudentCodeAndEmailExactlyAsInRoster() {
        // Roster lưu email có chữ hoa: phải lưu y nguyên để không vi phạm FK fk_students_roster
        when(rosterRepository.findByStudentCodeAndSchoolEmailIgnoreCase(CODE, EMAIL))
                .thenReturn(Optional.of(StudentRoster.builder().studentCode(CODE).schoolEmail("23520101@GM.UIT.EDU.VN").build()));

        service.start(request());

        ArgumentCaptor<Student> student = ArgumentCaptor.forClass(Student.class);
        verify(studentRepository).save(student.capture());
        assertThat(student.getValue().getEmail()).isEqualTo("23520101@GM.UIT.EDU.VN");
        verify(emailService).sendRegistrationCode(eq("23520101@GM.UIT.EDU.VN"), anyString(), anyInt());
    }

    @Test
    void start_rejectsStudentNotInRoster() {
        when(rosterRepository.findByStudentCodeAndSchoolEmailIgnoreCase(anyString(), anyString())).thenReturn(Optional.empty());

        assertError(() -> service.start(request()), ErrorCode.STUDENT_ROSTER_NOT_FOUND);
        verifyNoInteractions(emailService);
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void start_rejectsInvalidPhone() {
        assertError(() -> service.start(RegisterRequest.builder().studentCode(CODE).email(EMAIL).phoneNumber("abc").build()),
                ErrorCode.PHONE_INVALID);
    }

    @Test
    void start_samePendingStudentResendsCodeWithoutTouchingAccount() {
        Student pending = pendingStudent();
        when(studentRepository.findByStudentCode(CODE)).thenReturn(Optional.of(pending));

        service.start(request());

        verify(userRepository, never()).saveAndFlush(any());
        verify(verificationRepository).expireActiveCodes(eq(50), any());
        verify(emailService).sendRegistrationCode(eq(EMAIL), anyString(), eq(10));
        assertThat(pending.getUser().getPasswordHash()).isEqualTo("x");
    }

    @Test
    void start_enforcesResendCooldown() {
        when(studentRepository.findByStudentCode(CODE)).thenReturn(Optional.of(pendingStudent()));
        EmailVerification recent = EmailVerification.builder().build();
        recent.setCreatedAt(LocalDateTime.now().minusSeconds(10));
        when(verificationRepository.findTopByUserUserIdOrderByCreatedAtDesc(50)).thenReturn(Optional.of(recent));

        assertThatThrownBy(() -> service.start(request()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("giây")
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.OTP_RESEND_TOO_SOON);
        verifyNoInteractions(emailService);
    }

    @Test
    void start_rejectsAlreadyActivatedStudent() {
        Student active = pendingStudent();
        active.getUser().setStatus(UserStatus.ACTIVE);
        active.setIsEmailVerified(true);
        when(studentRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(active));

        assertError(() -> service.start(request()), ErrorCode.STUDENT_ALREADY_REGISTERED);
    }

    @Test
    void start_failedEmailDeletesCodeSoStudentCanRetryImmediately() {
        doThrow(new AppException(ErrorCode.EMAIL_SEND_FAILED)).when(emailService).sendRegistrationCode(anyString(), anyString(), anyInt());

        assertError(() -> service.start(request()), ErrorCode.EMAIL_SEND_FAILED);
        verify(verificationRepository).deleteById(7);
    }

    // ------------------------------------------------------------------ Bước 2: xác minh

    private EmailVerification code(String raw, int attempts) {
        return EmailVerification.builder().codeHash(passwordEncoder.encode(raw)).attempts(attempts)
                .expiresAt(LocalDateTime.now().plusMinutes(5)).build();
    }

    @Test
    void verify_correctCodeActivatesAccountWithChosenPassword() {
        Student pending = pendingStudent();
        when(studentRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(pending));
        EmailVerification v = code("123456", 0);
        when(verificationRepository.lockUsableByUserId(eq(50), any())).thenReturn(List.of(v));

        User user = service.verify(" " + EMAIL + " ", "123456", "Secret123", ALL, "v1");

        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(passwordEncoder.matches("Secret123", user.getPasswordHash())).isTrue();
        assertThat(pending.getIsEmailVerified()).isTrue();
        assertThat(v.getVerifiedAt()).isNotNull();
        verify(consentService).grant(user, ALL, "v1");
    }

    @Test
    void verify_writesStudentAndConsentsBeforeActivatingAccount() {
        // Trigger fn_student_activation kiểm tra Students + Student_Consents khi Users chuyển ACTIVE
        Student pending = pendingStudent();
        when(studentRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(pending));
        when(verificationRepository.lockUsableByUserId(eq(50), any())).thenReturn(List.of(code("123456", 0)));
        doAnswer(inv -> {
            assertThat(pending.getIsEmailVerified()).isTrue();
            assertThat(pending.getUser().getStatus()).isEqualTo(UserStatus.PENDING);
            return null;
        }).when(studentRepository).flush();

        service.verify(EMAIL, "123456", "Secret123", ALL, null);

        var order = inOrder(consentService, studentRepository);
        order.verify(consentService).grant(any(), eq(ALL), any());
        order.verify(studentRepository).flush();
        assertThat(pending.getUser().getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void verify_requiresAllFourConsentsWithoutCountingAnAttempt() {
        assertError(() -> service.verify(EMAIL, "123456", "Secret123", EnumSet.of(ConsentScope.DATA_PURPOSE), null),
                ErrorCode.STUDENT_NOT_VERIFIED);
        verifyNoInteractions(verificationRepository);
    }

    @Test
    void verify_wrongCodeCountsAttemptsAndBurnsAtLimit() {
        Student pending = pendingStudent();
        when(studentRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(pending));
        EmailVerification fresh = code("123456", 0);
        EmailVerification lastTry = code("654321", 4);
        when(verificationRepository.lockUsableByUserId(eq(50), any())).thenReturn(List.of(fresh, lastTry));

        assertError(() -> service.verify(EMAIL, "000000", "Secret123", ALL, null), ErrorCode.OTP_INVALID_OR_EXPIRED);

        assertThat(fresh.getAttempts()).isEqualTo(1);
        assertThat(lastTry.getAttempts()).isEqualTo(5);
        assertThat(lastTry.getExpiresAt()).isBeforeOrEqualTo(LocalDateTime.now());
        assertThat(pending.getUser().getStatus()).isEqualTo(UserStatus.PENDING);
    }

    @Test
    void verify_unknownOrAlreadyActiveEmailLooksLikeWrongCode() {
        assertError(() -> service.verify("khong-co@gm.uit.edu.vn", "123456", "Secret123", ALL, null), ErrorCode.OTP_INVALID_OR_EXPIRED);

        Student active = pendingStudent();
        active.getUser().setStatus(UserStatus.ACTIVE);
        when(studentRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(active));
        assertError(() -> service.verify(EMAIL, "123456", "Secret123", ALL, null), ErrorCode.OTP_INVALID_OR_EXPIRED);
        verify(verificationRepository, never()).lockUsableByUserId(any(), any());
    }
}
