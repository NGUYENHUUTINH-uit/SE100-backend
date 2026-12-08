package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.ForgotPasswordRequest;
import com.se100.se100backend.dto.ForgotPasswordResponse;
import com.se100.se100backend.dto.LoginResponse;
import com.se100.se100backend.dto.ResetPasswordRequest;
import com.se100.se100backend.dto.StudentLoginRequest;
import com.se100.se100backend.dto.VerifyPasswordResetOtpRequest;
import com.se100.se100backend.dto.VerifyPasswordResetOtpResponse;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.*;
import com.se100.se100backend.security.JwtTokenProvider;
import com.se100.se100backend.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * AuthServiceImpl điều phối luồng Quên mật khẩu: ghi log hệ thống và mở khóa brute-force khi đặt lại mật khẩu thành công.
 */
class PasswordResetAuthTest {

    private PasswordResetService passwordResetService;
    private SystemLogService systemLogService;
    private StudentRepository studentRepository;
    private RefreshTokenService refreshTokenService;
    private BCryptPasswordEncoder passwordEncoder;
    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        passwordResetService = mock(PasswordResetService.class);
        systemLogService = mock(SystemLogService.class);
        studentRepository = mock(StudentRepository.class);
        refreshTokenService = mock(RefreshTokenService.class);
        StudentConsentRepository consentRepository = mock(StudentConsentRepository.class);
        passwordEncoder = new BCryptPasswordEncoder(4);

        JwtTokenProvider tokenProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(tokenProvider, "jwtSecret", "test-secret-key-that-is-long-enough-for-hs256-signing!!");
        ReflectionTestUtils.setField(tokenProvider, "jwtExpiration", 900_000L);
        ReflectionTestUtils.invokeMethod(tokenProvider, "initSigningKey");

        authService = new AuthServiceImpl(mock(UserRepository.class), mock(CounselorRepository.class), studentRepository,
                mock(StudentRegistrationService.class), consentRepository, mock(EmergencyContactRepository.class),
                passwordEncoder, tokenProvider, refreshTokenService, systemLogService,
                mock(DeviceTokenService.class), mock(ContactInvitationService.class), passwordResetService);
        authService.initDummyHash();
        when(refreshTokenService.create(any())).thenReturn("refresh-token");
        when(consentRepository.findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(any())).thenReturn(List.of());
    }

    @Test
    void requestPasswordReset_logsSuccessAndReturnsChallenge() {
        User user = User.builder().userId(15).build();
        ForgotPasswordResponse response = ForgotPasswordResponse.builder().email("21520001@gm.uit.edu.vn").ttlSeconds(300).build();
        when(passwordResetService.requestReset(any())).thenReturn(new PasswordResetService.Requested(user, response));

        ForgotPasswordResponse actual = authService.requestPasswordReset(
                ForgotPasswordRequest.builder().studentCode("21520001").email("21520001@gm.uit.edu.vn").build());

        assertThat(actual).isSameAs(response);
        verify(systemLogService).log(user, AuthServiceImpl.ACTION_PASSWORD_RESET_REQUEST, LogResult.SUCCESS);
    }

    @Test
    void requestPasswordReset_logsDeniedOnException() {
        when(passwordResetService.requestReset(any())).thenThrow(new AppException(ErrorCode.PASSWORD_RESET_ACCOUNT_NOT_FOUND));

        assertThatThrownBy(() -> authService.requestPasswordReset(
                ForgotPasswordRequest.builder().studentCode("21520001").email("21520001@gm.uit.edu.vn").build()))
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PASSWORD_RESET_ACCOUNT_NOT_FOUND);
        verify(systemLogService).log(null, AuthServiceImpl.ACTION_PASSWORD_RESET_REQUEST, LogResult.DENIED);
    }

    @Test
    void verifyPasswordResetOtp_logsSuccessAndDenied() {
        User user = User.builder().userId(15).build();
        VerifyPasswordResetOtpResponse expected = VerifyPasswordResetOtpResponse.builder()
                .email("21520001@gm.uit.edu.vn").resetToken("tok").build();
        when(passwordResetService.verifyOtp("21520001@gm.uit.edu.vn", "123456"))
                .thenReturn(new PasswordResetService.Verified(user, expected));

        VerifyPasswordResetOtpResponse actual = authService.verifyPasswordResetOtp(
                VerifyPasswordResetOtpRequest.builder().email("21520001@gm.uit.edu.vn").otp("123456").build());

        assertThat(actual).isSameAs(expected);
        verify(systemLogService).log(user, AuthServiceImpl.ACTION_PASSWORD_RESET_VERIFY, LogResult.SUCCESS);

        when(passwordResetService.verifyOtp("21520001@gm.uit.edu.vn", "000000"))
                .thenThrow(new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED));
        assertThatThrownBy(() -> authService.verifyPasswordResetOtp(
                VerifyPasswordResetOtpRequest.builder().email("21520001@gm.uit.edu.vn").otp("000000").build()))
                .isInstanceOf(AppException.class);
        verify(systemLogService).log(null, AuthServiceImpl.ACTION_PASSWORD_RESET_VERIFY, LogResult.DENIED);
    }

    @Test
    void resetPassword_logsSuccessAndClearsLoginAttemptLockout() {
        User user = User.builder()
                .userId(15)
                .username("21520001")
                .passwordHash(passwordEncoder.encode("OldPass123"))
                .role(UserRole.STUDENT)
                .status(UserStatus.ACTIVE)
                .build();
        Student student = Student.builder()
                .studentId(15)
                .user(user)
                .studentCode("21520001")
                .email("21520001@gm.uit.edu.vn")
                .isEmailVerified(true)
                .build();
        when(studentRepository.findActiveByStudentCode("21520001")).thenReturn(Optional.of(student));
        when(studentRepository.findById(15)).thenReturn(Optional.of(student));

        // Bị khóa vì nhập sai mật khẩu 5 lần
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> authService.studentLogin(
                    StudentLoginRequest.builder().identifier("21520001").password("WrongPass1").build()))
                    .extracting(ex -> ((AppException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        }
        assertThatThrownBy(() -> authService.studentLogin(
                StudentLoginRequest.builder().identifier("21520001").password("OldPass123").build()))
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TOO_MANY_LOGIN_ATTEMPTS);

        // Đặt lại mật khẩu thành công phải mở khóa ngay
        when(passwordResetService.resetPassword(any())).thenAnswer(inv -> {
            user.setPasswordHash(passwordEncoder.encode("NewPass123"));
            return user;
        });

        authService.resetPassword(ResetPasswordRequest.builder()
                .email("21520001@gm.uit.edu.vn")
                .resetToken("raw-token")
                .newPassword("NewPass123")
                .confirmNewPassword("NewPass123")
                .logoutAllDevices(true)
                .build());

        verify(systemLogService).log(user, AuthServiceImpl.ACTION_PASSWORD_RESET_COMPLETE, LogResult.SUCCESS);

        LoginResponse loginResponse = authService.studentLogin(
                StudentLoginRequest.builder().identifier("21520001").password("NewPass123").build());
        assertThat(loginResponse.getAccessToken()).isNotBlank();
    }

    @Test
    void resetPassword_logsDeniedOnInvalidToken() {
        when(passwordResetService.resetPassword(any())).thenThrow(new AppException(ErrorCode.RESET_TOKEN_INVALID_OR_EXPIRED));

        assertThatThrownBy(() -> authService.resetPassword(ResetPasswordRequest.builder()
                .email("21520001@gm.uit.edu.vn")
                .resetToken("bad-token")
                .newPassword("NewPass123")
                .confirmNewPassword("NewPass123")
                .build()))
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.RESET_TOKEN_INVALID_OR_EXPIRED);
        verify(systemLogService).log(null, AuthServiceImpl.ACTION_PASSWORD_RESET_COMPLETE, LogResult.DENIED);
    }
}
