package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.ForgotPasswordRequest;
import com.se100.se100backend.dto.ResetPasswordRequest;
import com.se100.se100backend.entity.PasswordResetVerification;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.PasswordResetVerificationRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.service.EmailService;
import com.se100.se100backend.service.PasswordResetService;
import com.se100.se100backend.service.RefreshTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PasswordResetServiceImplTest {

    private static final String CODE = "21520001";
    private static final String EMAIL = "21520001@gm.uit.edu.vn";

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private StudentRepository studentRepository;
    private PasswordResetVerificationRepository verificationRepository;
    private EmailService emailService;
    private RefreshTokenService refreshTokenService;
    private PasswordResetServiceImpl service;

    @BeforeEach
    void setUp() {
        studentRepository = mock(StudentRepository.class);
        verificationRepository = mock(PasswordResetVerificationRepository.class);
        emailService = mock(EmailService.class);
        refreshTokenService = mock(RefreshTokenService.class);
        PlatformTransactionManager tm = mock(PlatformTransactionManager.class);
        when(tm.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        service = new PasswordResetServiceImpl(studentRepository, verificationRepository,
                passwordEncoder, emailService, refreshTokenService, tm, 5, 60, 5, 10);

        when(studentRepository.findActiveByStudentCode(CODE)).thenReturn(Optional.of(activeStudent()));
        when(studentRepository.findActiveByEmail(EMAIL)).thenReturn(Optional.of(activeStudent()));
        when(verificationRepository.findTopByUserUserIdOrderByCreatedAtDesc(any())).thenReturn(Optional.empty());
        when(verificationRepository.save(any())).thenAnswer(inv -> {
            PasswordResetVerification v = inv.getArgument(0);
            v.setResetId(11);
            v.setCreatedAt(LocalDateTime.now());
            return v;
        });
    }

    private Student activeStudent() {
        User user = User.builder()
                .userId(77)
                .username(CODE)
                .passwordHash(passwordEncoder.encode("OldPass123"))
                .role(UserRole.STUDENT)
                .status(UserStatus.ACTIVE)
                .build();
        return Student.builder()
                .studentId(77)
                .user(user)
                .studentCode(CODE)
                .email(EMAIL)
                .isEmailVerified(true)
                .build();
    }

    private ForgotPasswordRequest forgotRequest() {
        return ForgotPasswordRequest.builder()
                .studentCode(" " + CODE + " ")
                .email(" 21520001@GM.UIT.EDU.VN ")
                .build();
    }

    private void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(expected);
    }

    private static String sha256(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }

    // ------------------------------------------------------------------ Bước 1: yêu cầu OTP

    @Test
    void requestReset_activeStudentGeneratesHashedOtpAndEmails() {
        PasswordResetService.Requested requested = service.requestReset(forgotRequest());

        verify(verificationRepository).expireActiveChallenges(eq(77), any());
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordResetCode(eq(EMAIL), code.capture(), eq(5));
        ArgumentCaptor<PasswordResetVerification> saved = ArgumentCaptor.forClass(PasswordResetVerification.class);
        verify(verificationRepository).save(saved.capture());

        assertThat(code.getValue()).matches("\\d{6}");
        assertThat(passwordEncoder.matches(code.getValue(), saved.getValue().getCodeHash())).isTrue();
        assertThat(requested.response().getEmail()).isEqualTo(EMAIL);
        assertThat(requested.response().getTtlSeconds()).isEqualTo(300L);
        assertThat(requested.response().getResendAvailableAt()).isAfter(LocalDateTime.now().plusSeconds(55));
    }

    @Test
    void requestReset_rejectsMismatchedStudentCodeOrEmail() {
        assertError(() -> service.requestReset(ForgotPasswordRequest.builder()
                .studentCode(CODE).email("khac@gm.uit.edu.vn").build()), ErrorCode.PASSWORD_RESET_ACCOUNT_NOT_FOUND);

        when(studentRepository.findActiveByStudentCode("99999999")).thenReturn(Optional.empty());
        assertError(() -> service.requestReset(ForgotPasswordRequest.builder()
                .studentCode("99999999").email(EMAIL).build()), ErrorCode.PASSWORD_RESET_ACCOUNT_NOT_FOUND);
        verifyNoInteractions(emailService);
    }

    @Test
    void requestReset_rejectsPendingUnverifiedOrLockedStudent() {
        Student pending = activeStudent();
        pending.getUser().setStatus(UserStatus.PENDING);
        pending.setIsEmailVerified(false);
        when(studentRepository.findActiveByStudentCode(CODE)).thenReturn(Optional.of(pending));
        assertError(() -> service.requestReset(forgotRequest()), ErrorCode.ACCOUNT_NOT_ACTIVATED);

        Student locked = activeStudent();
        locked.getUser().setStatus(UserStatus.LOCKED);
        when(studentRepository.findActiveByStudentCode(CODE)).thenReturn(Optional.of(locked));
        assertError(() -> service.requestReset(forgotRequest()), ErrorCode.ACCOUNT_LOCKED);
        verifyNoInteractions(emailService);
    }

    @Test
    void requestReset_enforcesResendCooldown() {
        PasswordResetVerification recent = PasswordResetVerification.builder().build();
        recent.setCreatedAt(LocalDateTime.now().minusSeconds(10));
        when(verificationRepository.findTopByUserUserIdOrderByCreatedAtDesc(77)).thenReturn(Optional.of(recent));

        assertThatThrownBy(() -> service.requestReset(forgotRequest()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("giây")
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.OTP_RESEND_TOO_SOON);
        verifyNoInteractions(emailService);
    }

    @Test
    void requestReset_emailFailureDeletesRowSoStudentCanRetryImmediately() {
        doThrow(new AppException(ErrorCode.EMAIL_SEND_FAILED))
                .when(emailService).sendPasswordResetCode(anyString(), anyString(), anyInt());

        assertError(() -> service.requestReset(forgotRequest()), ErrorCode.EMAIL_SEND_FAILED);
        verify(verificationRepository).deleteById(11);
    }

    // ------------------------------------------------------------------ Bước 2: xác minh OTP

    private PasswordResetVerification usableOtp(String rawOtp, int attempts) {
        return PasswordResetVerification.builder()
                .resetId(21)
                .user(activeStudent().getUser())
                .email(EMAIL)
                .codeHash(passwordEncoder.encode(rawOtp))
                .attempts(attempts)
                .expiresAt(LocalDateTime.now().plusMinutes(5))
                .build();
    }

    @Test
    void verifyOtp_correctCodeIssuesSingleUseResetToken() {
        PasswordResetVerification v = usableOtp("123456", 0);
        when(verificationRepository.lockUsableOtpByUserId(eq(77), any())).thenReturn(List.of(v));

        PasswordResetService.Verified verified = service.verifyOtp(" " + EMAIL + " ", "123456");

        assertThat(verified.response().getEmail()).isEqualTo(EMAIL);
        assertThat(verified.response().getResetToken()).isNotBlank();
        assertThat(v.getVerifiedAt()).isNotNull();
        assertThat(v.getResetTokenHash()).isEqualTo(sha256(verified.response().getResetToken()));
        assertThat(v.getResetTokenExpiresAt()).isAfter(LocalDateTime.now().plusMinutes(9));
    }

    @Test
    void verifyOtp_wrongCodeCountsAttemptsAndBurnsAtLimit() {
        PasswordResetVerification fresh = usableOtp("123456", 0);
        PasswordResetVerification lastTry = usableOtp("654321", 4);
        when(verificationRepository.lockUsableOtpByUserId(eq(77), any())).thenReturn(List.of(fresh, lastTry));

        assertError(() -> service.verifyOtp(EMAIL, "000000"), ErrorCode.OTP_INVALID_OR_EXPIRED);

        assertThat(fresh.getAttempts()).isEqualTo(1);
        assertThat(lastTry.getAttempts()).isEqualTo(5);
        assertThat(lastTry.getExpiresAt()).isBeforeOrEqualTo(LocalDateTime.now());
    }

    @Test
    void verifyOtp_rejectsUnknownOrInactiveStudent() {
        when(studentRepository.findActiveByEmail("none@gm.uit.edu.vn")).thenReturn(Optional.empty());
        assertError(() -> service.verifyOtp("none@gm.uit.edu.vn", "123456"), ErrorCode.OTP_INVALID_OR_EXPIRED);

        Student locked = activeStudent();
        locked.getUser().setStatus(UserStatus.LOCKED);
        when(studentRepository.findActiveByEmail(EMAIL)).thenReturn(Optional.of(locked));
        assertError(() -> service.verifyOtp(EMAIL, "123456"), ErrorCode.OTP_INVALID_OR_EXPIRED);
        verify(verificationRepository, never()).lockUsableOtpByUserId(any(), any());
    }

    // ------------------------------------------------------------------ Bước 3: đặt lại mật khẩu

    private PasswordResetVerification verifiedChallenge(String rawToken, User user) {
        return PasswordResetVerification.builder()
                .resetId(31)
                .user(user)
                .email(EMAIL)
                .codeHash("ignored")
                .expiresAt(LocalDateTime.now().plusMinutes(4))
                .verifiedAt(LocalDateTime.now().minusSeconds(10))
                .resetTokenHash(sha256(rawToken))
                .resetTokenExpiresAt(LocalDateTime.now().plusMinutes(10))
                .build();
    }

    @Test
    void resetPassword_validTokenUpdatesPasswordConsumesTokenAndRevokesSessionsWhenRequested() {
        Student student = activeStudent();
        User user = student.getUser();
        String rawToken = "valid-reset-token";
        PasswordResetVerification v = verifiedChallenge(rawToken, user);
        when(verificationRepository.findByResetTokenHashForUpdate(sha256(rawToken))).thenReturn(Optional.of(v));

        service.resetPassword(ResetPasswordRequest.builder()
                .email(EMAIL)
                .resetToken(rawToken)
                .newPassword("NewPass123")
                .confirmNewPassword("NewPass123")
                .logoutAllDevices(true)
                .build());

        assertThat(passwordEncoder.matches("NewPass123", user.getPasswordHash())).isTrue();
        assertThat(v.getConsumedAt()).isNotNull();
        verify(verificationRepository).expireActiveChallenges(eq(77), any());
        verify(refreshTokenService).revokeAll(77);
    }

    @Test
    void resetPassword_whenLogoutAllDevicesFalseDoesNotRevokeTokens() {
        Student student = activeStudent();
        User user = student.getUser();
        String rawToken = "valid-reset-token-no-logout";
        PasswordResetVerification v = verifiedChallenge(rawToken, user);
        when(verificationRepository.findByResetTokenHashForUpdate(sha256(rawToken))).thenReturn(Optional.of(v));

        service.resetPassword(ResetPasswordRequest.builder()
                .email(EMAIL)
                .resetToken(rawToken)
                .newPassword("NewPass123")
                .confirmNewPassword("NewPass123")
                .logoutAllDevices(false)
                .build());

        assertThat(passwordEncoder.matches("NewPass123", user.getPasswordHash())).isTrue();
        verify(refreshTokenService, never()).revokeAll(any());
    }

    @Test
    void resetPassword_rejectsMismatchSameAsOldAndInvalidOrConsumedOrExpiredOrMismatchedEmailToken() {
        assertError(() -> service.resetPassword(ResetPasswordRequest.builder()
                .email(EMAIL).resetToken("tok").newPassword("NewPass123").confirmNewPassword("Khac1234").build()),
                ErrorCode.PASSWORD_CONFIRM_MISMATCH);

        when(verificationRepository.findByResetTokenHashForUpdate(sha256("missing"))).thenReturn(Optional.empty());
        assertError(() -> service.resetPassword(ResetPasswordRequest.builder()
                .email(EMAIL).resetToken("missing").newPassword("NewPass123").confirmNewPassword("NewPass123").build()),
                ErrorCode.RESET_TOKEN_INVALID_OR_EXPIRED);

        Student student = activeStudent();
        User user = student.getUser();

        PasswordResetVerification consumed = verifiedChallenge("consumed", user);
        consumed.setConsumedAt(LocalDateTime.now().minusSeconds(1));
        when(verificationRepository.findByResetTokenHashForUpdate(sha256("consumed"))).thenReturn(Optional.of(consumed));
        assertError(() -> service.resetPassword(ResetPasswordRequest.builder()
                .email(EMAIL).resetToken("consumed").newPassword("NewPass123").confirmNewPassword("NewPass123").build()),
                ErrorCode.RESET_TOKEN_INVALID_OR_EXPIRED);

        PasswordResetVerification expired = verifiedChallenge("expired", user);
        expired.setResetTokenExpiresAt(LocalDateTime.now().minusSeconds(1));
        when(verificationRepository.findByResetTokenHashForUpdate(sha256("expired"))).thenReturn(Optional.of(expired));
        assertError(() -> service.resetPassword(ResetPasswordRequest.builder()
                .email(EMAIL).resetToken("expired").newPassword("NewPass123").confirmNewPassword("NewPass123").build()),
                ErrorCode.RESET_TOKEN_INVALID_OR_EXPIRED);

        PasswordResetVerification validForEmailMismatch = verifiedChallenge("otherEmail", user);
        when(verificationRepository.findByResetTokenHashForUpdate(sha256("otherEmail"))).thenReturn(Optional.of(validForEmailMismatch));
        assertError(() -> service.resetPassword(ResetPasswordRequest.builder()
                .email("other@gm.uit.edu.vn").resetToken("otherEmail").newPassword("NewPass123").confirmNewPassword("NewPass123").build()),
                ErrorCode.RESET_TOKEN_INVALID_OR_EXPIRED);

        assertError(() -> service.resetPassword(ResetPasswordRequest.builder()
                .email(EMAIL).resetToken("otherEmail").newPassword("OldPass123").confirmNewPassword("OldPass123").build()),
                ErrorCode.PASSWORD_SAME_AS_OLD);
    }
}
