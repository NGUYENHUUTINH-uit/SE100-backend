package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.LoginResponse;
import com.se100.se100backend.dto.RegisterRequest;
import com.se100.se100backend.dto.RegisterResponse;
import com.se100.se100backend.dto.VerifyRegistrationRequest;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ConsentScope;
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
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * AuthServiceImpl điều phối đăng ký sinh viên: ghi nhật ký, kiểm tra xác nhận mật khẩu, đăng nhập sau khi xác minh.
 */
class StudentRegisterAuthTest {

    private StudentRegistrationService registrationService;
    private SystemLogService systemLogService;
    private StudentRepository studentRepository;
    private RefreshTokenService refreshTokenService;
    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        registrationService = mock(StudentRegistrationService.class);
        systemLogService = mock(SystemLogService.class);
        studentRepository = mock(StudentRepository.class);
        refreshTokenService = mock(RefreshTokenService.class);
        StudentConsentRepository consentRepository = mock(StudentConsentRepository.class);

        JwtTokenProvider tokenProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(tokenProvider, "jwtSecret", "test-secret-key-that-is-long-enough-for-hs256-signing!!");
        ReflectionTestUtils.setField(tokenProvider, "jwtExpiration", 900_000L);
        ReflectionTestUtils.invokeMethod(tokenProvider, "initSigningKey");

        authService = new AuthServiceImpl(mock(UserRepository.class), mock(CounselorRepository.class), studentRepository,
                registrationService, consentRepository, mock(EmergencyContactRepository.class),
                new BCryptPasswordEncoder(4), tokenProvider, refreshTokenService, systemLogService,
                mock(DeviceTokenService.class), mock(ContactInvitationService.class));
        authService.initDummyHash();
        when(refreshTokenService.create(any())).thenReturn("refresh-token");
        when(consentRepository.findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(any())).thenReturn(List.of());
    }

    @Test
    void register_logsSuccessWithNewAccount() {
        User pending = User.builder().userId(50).build();
        RegisterResponse response = RegisterResponse.builder().email("a@gm.uit.edu.vn").build();
        when(registrationService.start(any())).thenReturn(new StudentRegistrationService.Started(pending, response));

        assertThat(authService.register(RegisterRequest.builder().build())).isSameAs(response);
        verify(systemLogService).log(pending, AuthServiceImpl.ACTION_STUDENT_REGISTER, LogResult.SUCCESS);
    }

    @Test
    void register_logsDeniedWhenRosterDoesNotMatch() {
        when(registrationService.start(any())).thenThrow(new AppException(ErrorCode.STUDENT_ROSTER_NOT_FOUND));

        assertThatThrownBy(() -> authService.register(RegisterRequest.builder().build())).isInstanceOf(AppException.class);
        verify(systemLogService).log(null, AuthServiceImpl.ACTION_STUDENT_REGISTER, LogResult.DENIED);
    }

    private VerifyRegistrationRequest verifyRequest(String confirm) {
        return VerifyRegistrationRequest.builder().email("a@gm.uit.edu.vn").otp("123456")
                .password("Secret123").confirmPassword(confirm).consentScopes(java.util.EnumSet.allOf(ConsentScope.class)).build();
    }

    @Test
    void verify_rejectsPasswordMismatchBeforeCheckingCode() {
        assertThatThrownBy(() -> authService.verifyRegistration(verifyRequest("Secret124")))
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.PASSWORD_CONFIRM_MISMATCH);
        verifyNoInteractions(registrationService);
    }

    @Test
    void verify_logsInAndReportsMissingConsents() {
        User user = User.builder().userId(50).username("23520101").role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();
        when(registrationService.verify(eq("a@gm.uit.edu.vn"), eq("123456"), eq("Secret123"), any(), any())).thenReturn(user);
        when(studentRepository.findById(50)).thenReturn(Optional.of(Student.builder().studentId(50).fullName("An").isEmailVerified(true).build()));

        LoginResponse response = authService.verifyRegistration(verifyRequest("Secret123"));

        assertThat(response.getAccessToken()).isNotBlank();
        assertThat(response.getRefreshToken()).isEqualTo("refresh-token");
        assertThat(response.getEmailVerified()).isTrue();
        assertThat(response.getMissingConsents()).isNotNull();
        verify(systemLogService).log(user, AuthServiceImpl.ACTION_STUDENT_VERIFY_EMAIL, LogResult.SUCCESS);
    }

    @Test
    void verify_logsDeniedOnWrongCode() {
        when(registrationService.verify(any(), any(), any(), any(), any())).thenThrow(new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED));

        assertThatThrownBy(() -> authService.verifyRegistration(verifyRequest("Secret123"))).isInstanceOf(AppException.class);
        verify(systemLogService).log(null, AuthServiceImpl.ACTION_STUDENT_VERIFY_EMAIL, LogResult.DENIED);
    }
}
