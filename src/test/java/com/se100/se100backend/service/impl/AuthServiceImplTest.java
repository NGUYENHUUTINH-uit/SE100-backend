package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.ChangePasswordRequest;
import com.se100.se100backend.dto.LoginRequest;
import com.se100.se100backend.dto.LoginResponse;
import com.se100.se100backend.dto.RefreshTokenRequest;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.EmergencyContactRepository;
import com.se100.se100backend.repository.StudentConsentRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.JwtTokenProvider;
import com.se100.se100backend.service.ContactInvitationService;
import com.se100.se100backend.service.DeviceTokenService;
import com.se100.se100backend.service.RefreshTokenService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

class AuthServiceImplTest {

    private static final String PASSWORD = "Secret123";

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private UserRepository userRepository;
    private CounselorRepository counselorRepository;
    private StudentRepository studentRepository;
    private StudentConsentRepository studentConsentRepository;
    private EmergencyContactRepository emergencyContactRepository;
    private RefreshTokenService refreshTokenService;
    private SystemLogService systemLogService;
    private DeviceTokenService deviceTokenService;
    private ContactInvitationService contactInvitationService;
    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        counselorRepository = mock(CounselorRepository.class);
        studentRepository = mock(StudentRepository.class);
        studentConsentRepository = mock(StudentConsentRepository.class);
        emergencyContactRepository = mock(EmergencyContactRepository.class);
        refreshTokenService = mock(RefreshTokenService.class);
        systemLogService = mock(SystemLogService.class);
        deviceTokenService = mock(DeviceTokenService.class);
        contactInvitationService = mock(ContactInvitationService.class);

        JwtTokenProvider tokenProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(tokenProvider, "jwtSecret", "test-secret-key-that-is-long-enough-for-hs256-signing!!");
        ReflectionTestUtils.setField(tokenProvider, "jwtExpiration", 900_000L);
        ReflectionTestUtils.invokeMethod(tokenProvider, "initSigningKey");

        authService = new AuthServiceImpl(userRepository, counselorRepository, studentRepository,
                studentConsentRepository, emergencyContactRepository, passwordEncoder, tokenProvider,
                refreshTokenService, systemLogService, deviceTokenService, contactInvitationService);
        authService.initDummyHash();

        when(refreshTokenService.create(any())).thenReturn("refresh-token");
    }

    private User user(UserRole role, UserStatus status) {
        User user = User.builder()
                .userId(7)
                .username("staff01")
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .role(role)
                .status(status)
                .build();
        when(userRepository.findByUsernameAndDeletedAtIsNull("staff01")).thenReturn(Optional.of(user));
        return user;
    }

    private LoginRequest request(String password) {
        return LoginRequest.builder().username("staff01").password(password).build();
    }

    private void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"COUNSELOR", "ADMIN"})
    void staffLogin_succeedsForStaffRoles(UserRole role) {
        User user = user(role, UserStatus.ACTIVE);
        when(counselorRepository.findById(7)).thenReturn(Optional.of(Counselor.builder().fullName("Nguyễn Văn A").build()));

        LoginResponse response = authService.staffLogin(request(PASSWORD));

        assertThat(response.getAccessToken()).isNotBlank();
        assertThat(response.getRefreshToken()).isEqualTo("refresh-token");
        assertThat(response.getExpiresIn()).isEqualTo(900L);
        assertThat(response.getRole()).isEqualTo(role);
        assertThat(response.getFullName()).isEqualTo(role == UserRole.COUNSELOR ? "Nguyễn Văn A" : null);
        verify(systemLogService).log(user, AuthServiceImpl.ACTION_STAFF_LOGIN, LogResult.SUCCESS);
    }

    @Test
    void staffLogin_locksAfterRepeatedWrongPasswords() {
        user(UserRole.COUNSELOR, UserStatus.ACTIVE);
        for (int i = 0; i < com.se100.se100backend.security.LoginAttemptLimiter.MAX_FAILURES; i++) {
            assertError(() -> authService.staffLogin(request("WrongPass1")), ErrorCode.INVALID_CREDENTIALS);
        }
        // Đã khóa: mật khẩu đúng cũng bị từ chối cho tới khi hết thời gian khóa
        assertError(() -> authService.staffLogin(request(PASSWORD)), ErrorCode.TOO_MANY_LOGIN_ATTEMPTS);
    }

    @Test
    void staffLogin_unknownUserLocksLikeARealAccount() {
        when(userRepository.findByUsernameAndDeletedAtIsNull(anyString())).thenReturn(Optional.empty());
        for (int i = 0; i < com.se100.se100backend.security.LoginAttemptLimiter.MAX_FAILURES; i++) {
            assertError(() -> authService.staffLogin(request("WrongPass1")), ErrorCode.INVALID_CREDENTIALS);
        }
        // Không tồn tại cũng trả 429 như tài khoản thật bị khóa: không dò được tài khoản nào có thật
        assertError(() -> authService.staffLogin(request("WrongPass1")), ErrorCode.TOO_MANY_LOGIN_ATTEMPTS);
    }

    @Test
    void staffLogin_wrongPasswordAndUnknownUserReturnSameError() {
        user(UserRole.COUNSELOR, UserStatus.ACTIVE);
        assertError(() -> authService.staffLogin(request("WrongPass1")), ErrorCode.INVALID_CREDENTIALS);

        when(userRepository.findByUsernameAndDeletedAtIsNull(anyString())).thenReturn(Optional.empty());
        assertError(() -> authService.staffLogin(request(PASSWORD)), ErrorCode.INVALID_CREDENTIALS);

        verify(systemLogService).log(isNull(), eq(AuthServiceImpl.ACTION_STAFF_LOGIN), eq(LogResult.DENIED));
        verify(refreshTokenService, never()).create(any());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT", "CONTACT"})
    void staffLogin_rejectsNonStaffRoles(UserRole role) {
        User user = user(role, UserStatus.ACTIVE);

        assertError(() -> authService.staffLogin(request(PASSWORD)), ErrorCode.STAFF_ONLY);
        verify(systemLogService).log(user, AuthServiceImpl.ACTION_STAFF_LOGIN, LogResult.DENIED);
    }

    @Test
    void login_stillAllowsStudents() {
        user(UserRole.STUDENT, UserStatus.ACTIVE);
        assertThat(authService.login(request(PASSWORD)).getRole()).isEqualTo(UserRole.STUDENT);
    }

    @Test
    void staffLogin_rejectsPendingAccount() {
        user(UserRole.COUNSELOR, UserStatus.PENDING);
        assertError(() -> authService.staffLogin(request(PASSWORD)), ErrorCode.ACCOUNT_NOT_ACTIVATED);
    }

    @ParameterizedTest
    @EnumSource(value = UserStatus.class, names = {"LOCKED", "SUSPENDED"})
    void staffLogin_rejectsLockedAccount(UserStatus status) {
        user(UserRole.ADMIN, status);
        assertError(() -> authService.staffLogin(request(PASSWORD)), ErrorCode.ACCOUNT_LOCKED);
    }

    @Test
    void staffLogin_lockedAccountWithWrongPasswordDoesNotRevealStatus() {
        user(UserRole.ADMIN, UserStatus.LOCKED);
        assertError(() -> authService.staffLogin(request("WrongPass1")), ErrorCode.INVALID_CREDENTIALS);
    }

    @Test
    void refresh_returnsNewTokenPair() {
        User user = user(UserRole.ADMIN, UserStatus.ACTIVE);
        when(refreshTokenService.rotate("old")).thenReturn(new RefreshTokenService.RotatedToken(user, "new"));

        LoginResponse response = authService.refresh(RefreshTokenRequest.builder().refreshToken("old").build());

        assertThat(response.getRefreshToken()).isEqualTo("new");
        assertThat(response.getAccessToken()).isNotBlank();
        verify(systemLogService).log(user, AuthServiceImpl.ACTION_TOKEN_REFRESH, LogResult.SUCCESS);
    }

    @Test
    void refresh_logsDeniedWhenTokenInvalid() {
        when(refreshTokenService.rotate("bad")).thenThrow(new AppException(ErrorCode.REFRESH_TOKEN_INVALID));

        assertError(() -> authService.refresh(RefreshTokenRequest.builder().refreshToken("bad").build()),
                ErrorCode.REFRESH_TOKEN_INVALID);
        verify(systemLogService).log(null, AuthServiceImpl.ACTION_TOKEN_REFRESH, LogResult.DENIED);
    }

    @Test
    void changePassword_rejectsWrongCurrentPassword() {
        User user = user(UserRole.COUNSELOR, UserStatus.ACTIVE);
        when(userRepository.findById(7)).thenReturn(Optional.of(user));

        assertError(() -> authService.changePassword(user, changeRequest("WrongPass1", "NewSecret1", "NewSecret1")),
                ErrorCode.CURRENT_PASSWORD_INCORRECT);
        verify(refreshTokenService, never()).revokeAll(any());
    }

    @Test
    void changePassword_rejectsMismatchAndSamePassword() {
        User user = user(UserRole.COUNSELOR, UserStatus.ACTIVE);
        when(userRepository.findById(7)).thenReturn(Optional.of(user));

        assertError(() -> authService.changePassword(user, changeRequest(PASSWORD, "NewSecret1", "NewSecret2")),
                ErrorCode.PASSWORD_CONFIRM_MISMATCH);
        assertError(() -> authService.changePassword(user, changeRequest(PASSWORD, PASSWORD, PASSWORD)),
                ErrorCode.PASSWORD_SAME_AS_OLD);
    }

    @Test
    void changePassword_updatesHashAndRevokesAllSessions() {
        User user = user(UserRole.COUNSELOR, UserStatus.ACTIVE);
        when(userRepository.findById(7)).thenReturn(Optional.of(user));

        authService.changePassword(user, changeRequest(PASSWORD, "NewSecret1", "NewSecret1"));

        assertThat(passwordEncoder.matches("NewSecret1", user.getPasswordHash())).isTrue();
        verify(refreshTokenService).revokeAll(7);
        verify(systemLogService).log(user, AuthServiceImpl.ACTION_CHANGE_PASSWORD, LogResult.SUCCESS);
    }

    private ChangePasswordRequest changeRequest(String current, String next, String confirm) {
        return ChangePasswordRequest.builder()
                .currentPassword(current)
                .newPassword(next)
                .confirmNewPassword(confirm)
                .build();
    }
}
