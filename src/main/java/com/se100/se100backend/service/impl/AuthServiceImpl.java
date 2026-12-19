package com.se100.se100backend.service.impl;

import com.se100.se100backend.security.LoginAttemptLimiter;
import com.se100.se100backend.dto.*;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.EmergencyContact;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.StudentConsent;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ConsentAction;
import com.se100.se100backend.enums.ConsentScope;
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
import com.se100.se100backend.service.AuthService;
import com.se100.se100backend.service.ContactInvitationService;
import com.se100.se100backend.service.DeviceTokenService;
import com.se100.se100backend.service.PasswordResetService;
import com.se100.se100backend.service.RefreshTokenService;
import com.se100.se100backend.service.StudentRegistrationService;
import com.se100.se100backend.service.SystemLogService;
import com.se100.se100backend.service.UserAvatarService;
import com.se100.se100backend.util.PhoneNumberNormalizer;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
public class AuthServiceImpl implements AuthService {

    static final String ACTION_LOGIN = "LOGIN";
    static final String ACTION_STAFF_LOGIN = "STAFF_LOGIN";
    static final String ACTION_STUDENT_LOGIN = "STUDENT_LOGIN";
    static final String ACTION_CONTACT_LOGIN = "CONTACT_LOGIN";
    static final String ACTION_CONTACT_REGISTER = "CONTACT_REGISTER";
    static final String ACTION_TOKEN_REFRESH = "TOKEN_REFRESH";
    static final String ACTION_LOGOUT = "LOGOUT";
    static final String ACTION_CHANGE_PASSWORD = "CHANGE_PASSWORD";
    static final String ACTION_STUDENT_REGISTER = "STUDENT_REGISTER";
    static final String ACTION_STUDENT_VERIFY_EMAIL = "STUDENT_VERIFY_EMAIL";
    static final String ACTION_PASSWORD_RESET_REQUEST = "PASSWORD_RESET_REQUEST";
    static final String ACTION_PASSWORD_RESET_VERIFY = "PASSWORD_RESET_VERIFY";
    static final String ACTION_PASSWORD_RESET_COMPLETE = "PASSWORD_RESET_COMPLETE";

    private static final Set<UserRole> ALL_ROLES = EnumSet.allOf(UserRole.class);
    private static final Set<UserRole> STAFF_ROLES = EnumSet.of(UserRole.COUNSELOR, UserRole.ADMIN);
    private static final Set<UserRole> STUDENT_ROLES = EnumSet.of(UserRole.STUDENT);
    private static final Set<UserRole> CONTACT_ROLES = EnumSet.of(UserRole.CONTACT);

    private final UserRepository userRepository;
    private final CounselorRepository counselorRepository;
    private final StudentRepository studentRepository;
    private final StudentRegistrationService studentRegistrationService;
    private final PasswordResetService passwordResetService;
    private final StudentConsentRepository studentConsentRepository;
    private final EmergencyContactRepository emergencyContactRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final RefreshTokenService refreshTokenService;
    private final SystemLogService systemLogService;
    private final DeviceTokenService deviceTokenService;
    private final ContactInvitationService contactInvitationService;
    private UserAvatarService userAvatarService;

    @Autowired(required = false)
    public void setUserAvatarService(UserAvatarService userAvatarService) {
        this.userAvatarService = userAvatarService;
    }

    private String resolveAvatarUrl(Integer userId) {
        return userAvatarService != null ? userAvatarService.resolveAvatarUrl(userId) : null;
    }

    /** Hash giả để so mật khẩu khi username không tồn tại, tránh lộ thông tin qua thời gian phản hồi */
    private String dummyPasswordHash;

    @Autowired
    public AuthServiceImpl(UserRepository userRepository,
                           CounselorRepository counselorRepository,
                           StudentRepository studentRepository,
                           StudentRegistrationService studentRegistrationService,
                           StudentConsentRepository studentConsentRepository,
                           EmergencyContactRepository emergencyContactRepository,
                           PasswordEncoder passwordEncoder,
                           JwtTokenProvider tokenProvider,
                           RefreshTokenService refreshTokenService,
                           SystemLogService systemLogService,
                           DeviceTokenService deviceTokenService,
                           ContactInvitationService contactInvitationService,
                           PasswordResetService passwordResetService) {
        this.userRepository = userRepository;
        this.counselorRepository = counselorRepository;
        this.studentRepository = studentRepository;
        this.studentRegistrationService = studentRegistrationService;
        this.passwordResetService = passwordResetService;
        this.studentConsentRepository = studentConsentRepository;
        this.emergencyContactRepository = emergencyContactRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenProvider = tokenProvider;
        this.refreshTokenService = refreshTokenService;
        this.systemLogService = systemLogService;
        this.deviceTokenService = deviceTokenService;
        this.contactInvitationService = contactInvitationService;
    }

    public AuthServiceImpl(UserRepository userRepository,
                           CounselorRepository counselorRepository,
                           StudentRepository studentRepository,
                           StudentRegistrationService studentRegistrationService,
                           StudentConsentRepository studentConsentRepository,
                           EmergencyContactRepository emergencyContactRepository,
                           PasswordEncoder passwordEncoder,
                           JwtTokenProvider tokenProvider,
                           RefreshTokenService refreshTokenService,
                           SystemLogService systemLogService,
                           DeviceTokenService deviceTokenService,
                           ContactInvitationService contactInvitationService) {
        this(userRepository, counselorRepository, studentRepository, studentRegistrationService,
                studentConsentRepository, emergencyContactRepository, passwordEncoder, tokenProvider,
                refreshTokenService, systemLogService, deviceTokenService, contactInvitationService, null);
    }

    public AuthServiceImpl(UserRepository userRepository,
                           CounselorRepository counselorRepository,
                           StudentRepository studentRepository,
                           StudentConsentRepository studentConsentRepository,
                           EmergencyContactRepository emergencyContactRepository,
                           PasswordEncoder passwordEncoder,
                           JwtTokenProvider tokenProvider,
                           RefreshTokenService refreshTokenService,
                           SystemLogService systemLogService,
                           DeviceTokenService deviceTokenService,
                           ContactInvitationService contactInvitationService) {
        this(userRepository, counselorRepository, studentRepository, null, studentConsentRepository,
                emergencyContactRepository, passwordEncoder, tokenProvider, refreshTokenService,
                systemLogService, deviceTokenService, contactInvitationService, null);
    }

    @PostConstruct
    void initDummyHash() {
        dummyPasswordHash = passwordEncoder.encode("dummy-password-for-timing-equalization");
    }

    @Override
    public RegisterResponse register(RegisterRequest request) {
        StudentRegistrationService.Started started;
        try {
            started = studentRegistrationService.start(request);
        } catch (AppException ex) {
            systemLogService.log(null, ACTION_STUDENT_REGISTER, LogResult.DENIED);
            throw ex;
        }
        systemLogService.log(started.user(), ACTION_STUDENT_REGISTER, LogResult.SUCCESS);
        return started.response();
    }

    @Override
    public LoginResponse verifyRegistration(VerifyRegistrationRequest request) {
        validateDevice(request);
        if (!request.getPassword().equals(request.getConfirmPassword())) {
            throw new AppException(ErrorCode.PASSWORD_CONFIRM_MISMATCH);
        }
        User user;
        try {
            user = studentRegistrationService.verify(request.getEmail(), request.getOtp(), request.getPassword(),
                    request.getConsentScopes(), request.getPolicyVersion());
        } catch (AppException ex) {
            systemLogService.log(null, ACTION_STUDENT_VERIFY_EMAIL, LogResult.DENIED);
            throw ex;
        }
        systemLogService.log(user, ACTION_STUDENT_VERIFY_EMAIL, LogResult.SUCCESS);
        registerDevice(user, request);
        return buildLoginResponse(user);
    }

    @Override
    public ForgotPasswordResponse requestPasswordReset(ForgotPasswordRequest request) {
        PasswordResetService.Requested requested;
        try {
            requested = passwordResetService.requestReset(request);
        } catch (AppException ex) {
            systemLogService.log(null, ACTION_PASSWORD_RESET_REQUEST, LogResult.DENIED);
            throw ex;
        }
        systemLogService.log(requested.user(), ACTION_PASSWORD_RESET_REQUEST, LogResult.SUCCESS);
        return requested.response();
    }

    @Override
    public VerifyPasswordResetOtpResponse verifyPasswordResetOtp(VerifyPasswordResetOtpRequest request) {
        PasswordResetService.Verified verified;
        try {
            verified = passwordResetService.verifyOtp(request.getEmail(), request.getOtp());
        } catch (AppException ex) {
            systemLogService.log(null, ACTION_PASSWORD_RESET_VERIFY, LogResult.DENIED);
            throw ex;
        }
        systemLogService.log(verified.user(), ACTION_PASSWORD_RESET_VERIFY, LogResult.SUCCESS);
        return verified.response();
    }

    @Override
    public void resetPassword(ResetPasswordRequest request) {
        User user;
        try {
            user = passwordResetService.resetPassword(request);
        } catch (AppException ex) {
            systemLogService.log(null, ACTION_PASSWORD_RESET_COMPLETE, LogResult.DENIED);
            throw ex;
        }
        // Xóa khóa đăng nhập sai nếu trước đó sinh viên quên mật khẩu nên thử sai nhiều lần
        loginAttemptLimiter.recordSuccess(limiterKey(user, null, null));
        systemLogService.log(user, ACTION_PASSWORD_RESET_COMPLETE, LogResult.SUCCESS);
    }

    @Override
    public LoginResponse login(LoginRequest request) {
        return buildLoginResponse(authenticate(findByUsername(request.getUsername()), request.getUsername(), request.getPassword(),
                ALL_ROLES, ErrorCode.UNAUTHORIZED, ACTION_LOGIN));
    }

    @Override
    public LoginResponse staffLogin(LoginRequest request) {
        return buildLoginResponse(authenticate(findByUsername(request.getUsername()), request.getUsername(), request.getPassword(),
                STAFF_ROLES, ErrorCode.STAFF_ONLY, ACTION_STAFF_LOGIN));
    }

    @Override
    public LoginResponse studentLogin(StudentLoginRequest request) {
        validateDevice(request);
        String identifier = request.getIdentifier().trim();
        Optional<Student> student = identifier.contains("@")
                ? studentRepository.findActiveByEmail(identifier)
                : studentRepository.findActiveByStudentCode(identifier);

        User user = authenticate(student.map(Student::getUser), identifier, request.getPassword(),
                STUDENT_ROLES, ErrorCode.STUDENT_ONLY, ACTION_STUDENT_LOGIN);
        registerDevice(user, request);
        return buildLoginResponse(user);
    }

    @Override
    public LoginResponse contactLogin(ContactLoginRequest request) {
        validateDevice(request);
        // Số sai định dạng vẫn đi qua so mật khẩu giả và trả cùng lỗi, để không phân biệt được
        Optional<User> candidate = PhoneNumberNormalizer.normalize(request.getPhoneNumber())
                .flatMap(userRepository::findByUsernameAndDeletedAtIsNull);

        User user = authenticate(candidate, request.getPhoneNumber(), request.getPassword(),
                CONTACT_ROLES, ErrorCode.CONTACT_ONLY, ACTION_CONTACT_LOGIN);
        registerDevice(user, request);
        return buildLoginResponse(user);
    }

    @Override
    public LoginResponse registerContact(ContactRegisterRequest request) {
        validateDevice(request);
        if (!request.getPassword().equals(request.getConfirmPassword())) {
            throw new AppException(ErrorCode.PASSWORD_CONFIRM_MISMATCH);
        }
        String phone = PhoneNumberNormalizer.normalize(request.getPhoneNumber())
                .orElseThrow(() -> new AppException(ErrorCode.PHONE_INVALID));

        User user;
        try {
            user = contactInvitationService.registerContact(phone, request.getInvitationCode(), request.getPassword());
        } catch (DataIntegrityViolationException ex) {
            // Hai request đăng ký cùng số chạy đồng thời: unique constraint của Username chặn lại
            systemLogService.log(null, ACTION_CONTACT_REGISTER, LogResult.DENIED);
            throw new AppException(ErrorCode.PHONE_ALREADY_REGISTERED);
        } catch (AppException ex) {
            systemLogService.log(null, ACTION_CONTACT_REGISTER, LogResult.DENIED);
            throw ex;
        }

        // Ghi log sau khi tài khoản đã commit (xem ContactInvitationServiceImpl#link)
        systemLogService.log(user, ACTION_CONTACT_REGISTER, LogResult.SUCCESS);
        registerDevice(user, request);
        return buildLoginResponse(user);
    }

    @Override
    public LoginResponse refresh(RefreshTokenRequest request) {
        RefreshTokenService.RotatedToken rotated;
        try {
            rotated = refreshTokenService.rotate(request.getRefreshToken());
        } catch (AppException ex) {
            systemLogService.log(null, ACTION_TOKEN_REFRESH, LogResult.DENIED);
            throw ex;
        }
        systemLogService.log(rotated.user(), ACTION_TOKEN_REFRESH, LogResult.SUCCESS);
        return buildLoginResponse(rotated.user(), rotated.refreshToken());
    }

    @Override
    public void logout(RefreshTokenRequest request) {
        refreshTokenService.revoke(request.getRefreshToken()).ifPresent(user -> {
            if (StringUtils.hasText(request.getFcmToken())) {
                deviceTokenService.unregister(user.getUserId(), request.getFcmToken());
            }
            systemLogService.log(user, ACTION_LOGOUT, LogResult.SUCCESS);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public MeResponse getCurrentUser(User principal) {
        MeResponse.MeResponseBuilder builder = MeResponse.builder()
                .userId(principal.getUserId())
                .username(principal.getUsername())
                .role(principal.getRole())
                .status(principal.getStatus())
                .avatarUrl(resolveAvatarUrl(principal.getUserId()));

        switch (principal.getRole()) {
            case COUNSELOR -> counselorRepository.findById(principal.getUserId()).ifPresent(counselor -> builder
                    .fullName(counselor.getFullName())
                    .specialization(counselor.getSpecialization())
                    .internalPhone(counselor.getInternalPhone()));
            case STUDENT -> studentRepository.findById(principal.getUserId()).ifPresent(student -> builder
                    .fullName(student.getFullName())
                    .studentCode(student.getStudentCode())
                    .email(student.getEmail()));
            default -> {
            }
        }
        return builder.build();
    }

    @Override
    @Transactional
    public void changePassword(User principal, ChangePasswordRequest request) {
        User user = userRepository.findById(principal.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            systemLogService.log(user, ACTION_CHANGE_PASSWORD, LogResult.DENIED);
            throw new AppException(ErrorCode.CURRENT_PASSWORD_INCORRECT);
        }
        if (!request.getNewPassword().equals(request.getConfirmNewPassword())) {
            throw new AppException(ErrorCode.PASSWORD_CONFIRM_MISMATCH);
        }
        if (passwordEncoder.matches(request.getNewPassword(), user.getPasswordHash())) {
            throw new AppException(ErrorCode.PASSWORD_SAME_AS_OLD);
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        // Buộc đăng nhập lại trên mọi thiết bị khác
        refreshTokenService.revokeAll(user.getUserId());
        systemLogService.log(user, ACTION_CHANGE_PASSWORD, LogResult.SUCCESS);
    }

    private Optional<User> findByUsername(String username) {
        return userRepository.findByUsernameAndDeletedAtIsNull(username);
    }

    /**
     * Xác thực dùng chung cho mọi cổng. Không tìm thấy tài khoản và sai mật khẩu trả cùng một lỗi
     * để không lộ tài khoản nào tồn tại. Trạng thái và vai trò chỉ được kiểm tra sau khi mật khẩu đúng.
     */
    private final LoginAttemptLimiter loginAttemptLimiter = new LoginAttemptLimiter();

    /**
     * Tài khoản thật đếm theo UserID; tên đăng nhập không tồn tại đếm theo cổng + tên đã nhập, để cũng bị khóa
     * sau MAX_FAILURES lần như tài khoản thật (không lộ tài khoản nào tồn tại qua lỗi 429).
     */
    private static String limiterKey(User user, String action, String identifier) {
        if (user != null) return "u:" + user.getUserId();
        return "x:" + action + ":" + (identifier == null ? "" : identifier.trim().toLowerCase(java.util.Locale.ROOT));
    }

    private User authenticate(Optional<User> candidate, String identifier, String password, Set<UserRole> allowedRoles,
                              ErrorCode wrongPortalError, String action) {
        User user = candidate.filter(found -> !found.isDeleted()).orElse(null);
        String limiterKey = limiterKey(user, action, identifier);
        if (loginAttemptLimiter.isLocked(limiterKey)) {
            systemLogService.log(user, action, LogResult.DENIED);
            throw new AppException(ErrorCode.TOO_MANY_LOGIN_ATTEMPTS);
        }

        String hashToCheck = user != null ? user.getPasswordHash() : dummyPasswordHash;
        boolean passwordMatches = passwordEncoder.matches(password, hashToCheck);
        if (user == null || !passwordMatches) {
            loginAttemptLimiter.recordFailure(limiterKey);
            systemLogService.log(user, action, LogResult.DENIED);
            throw new AppException(ErrorCode.INVALID_CREDENTIALS);
        }

        if (user.getStatus() == UserStatus.PENDING) {
            systemLogService.log(user, action, LogResult.DENIED);
            throw new AppException(ErrorCode.ACCOUNT_NOT_ACTIVATED);
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            systemLogService.log(user, action, LogResult.DENIED);
            throw new AppException(ErrorCode.ACCOUNT_LOCKED);
        }
        if (!allowedRoles.contains(user.getRole())) {
            systemLogService.log(user, action, LogResult.DENIED);
            throw new AppException(wrongPortalError);
        }

        loginAttemptLimiter.recordSuccess(limiterKey);
        systemLogService.log(user, action, LogResult.SUCCESS);
        return user;
    }

    private void validateDevice(DeviceRegistration request) {
        if (StringUtils.hasText(request.getFcmToken()) && request.getPlatform() == null) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Thiếu platform khi gửi kèm fcmToken");
        }
    }

    private void registerDevice(User user, DeviceRegistration request) {
        if (StringUtils.hasText(request.getFcmToken())) {
            deviceTokenService.register(user, request.getFcmToken(), request.getPlatform());
        }
    }

    private LoginResponse buildLoginResponse(User user) {
        return buildLoginResponse(user, refreshTokenService.create(user));
    }

    /** Dùng chung cho đăng nhập và /refresh, bổ sung thông tin theo vai trò để app điều hướng */
    private LoginResponse buildLoginResponse(User user, String refreshToken) {
        LoginResponse.LoginResponseBuilder builder = LoginResponse.builder()
                .accessToken(tokenProvider.generateToken(user))
                .tokenType("Bearer")
                .expiresIn(tokenProvider.getJwtExpiration() / 1000)
                .refreshToken(refreshToken)
                .userId(user.getUserId())
                .username(user.getUsername())
                .role(user.getRole())
                .avatarUrl(resolveAvatarUrl(user.getUserId()));

        switch (user.getRole()) {
            case COUNSELOR -> counselorRepository.findById(user.getUserId())
                    .map(Counselor::getFullName)
                    .ifPresent(builder::fullName);
            case STUDENT -> studentRepository.findById(user.getUserId()).ifPresent(student -> builder
                    .fullName(student.getFullName())
                    .studentCode(student.getStudentCode())
                    .emailVerified(student.getIsEmailVerified())
                    .missingConsents(findMissingConsents(student.getStudentId())));
            case CONTACT -> {
                List<EmergencyContact> links = emergencyContactRepository.findActiveByUserId(user.getUserId());
                // Bảng Users không có họ tên: lấy tên sinh viên đã khai cho người liên hệ này
                links.stream().findFirst().map(EmergencyContact::getFullName).ifPresent(builder::fullName);
                builder.linkedStudents(links.stream().map(LinkedStudentResponse::from).toList());
            }
            default -> {
            }
        }
        return builder.build();
    }

    /** FR-03: phạm vi nào có bản ghi mới nhất khác GRANTED (hoặc chưa có bản ghi) là còn thiếu */
    private List<ConsentScope> findMissingConsents(Integer studentId) {
        return List.copyOf(EnumSet.complementOf(StudentConsentServiceImpl.grantedScopes(
                studentConsentRepository.findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(studentId))));
    }
}
