package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.*;
import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.CounselorRepository;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.JwtTokenProvider;
import com.se100.se100backend.service.AuthService;
import com.se100.se100backend.service.RefreshTokenService;
import com.se100.se100backend.service.SystemLogService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    static final String ACTION_LOGIN = "LOGIN";
    static final String ACTION_STAFF_LOGIN = "STAFF_LOGIN";
    static final String ACTION_TOKEN_REFRESH = "TOKEN_REFRESH";
    static final String ACTION_LOGOUT = "LOGOUT";
    static final String ACTION_CHANGE_PASSWORD = "CHANGE_PASSWORD";

    private static final Set<UserRole> ALL_ROLES = EnumSet.allOf(UserRole.class);
    private static final Set<UserRole> STAFF_ROLES = EnumSet.of(UserRole.COUNSELOR, UserRole.ADMIN);

    private final UserRepository userRepository;
    private final CounselorRepository counselorRepository;
    private final StudentRepository studentRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final RefreshTokenService refreshTokenService;
    private final SystemLogService systemLogService;

    /** Hash giả để so mật khẩu khi username không tồn tại, tránh lộ thông tin qua thời gian phản hồi */
    private String dummyPasswordHash;

    @PostConstruct
    void initDummyHash() {
        dummyPasswordHash = passwordEncoder.encode("dummy-password-for-timing-equalization");
    }

    @Override
    public LoginResponse login(LoginRequest request) {
        return buildLoginResponse(authenticate(request, ALL_ROLES, ACTION_LOGIN));
    }

    @Override
    public LoginResponse staffLogin(LoginRequest request) {
        return buildLoginResponse(authenticate(request, STAFF_ROLES, ACTION_STAFF_LOGIN));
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
        refreshTokenService.revoke(request.getRefreshToken())
                .ifPresent(user -> systemLogService.log(user, ACTION_LOGOUT, LogResult.SUCCESS));
    }

    @Override
    @Transactional(readOnly = true)
    public MeResponse getCurrentUser(User principal) {
        MeResponse.MeResponseBuilder builder = MeResponse.builder()
                .userId(principal.getUserId())
                .username(principal.getUsername())
                .role(principal.getRole())
                .status(principal.getStatus());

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

    /**
     * Xác thực dùng chung. Sai username và sai mật khẩu trả cùng một lỗi để không lộ tài khoản nào tồn tại.
     * Trạng thái và vai trò chỉ được kiểm tra sau khi mật khẩu đúng.
     */
    private User authenticate(LoginRequest request, Set<UserRole> allowedRoles, String action) {
        User user = userRepository.findByUsernameAndDeletedAtIsNull(request.getUsername()).orElse(null);

        String hashToCheck = user != null ? user.getPasswordHash() : dummyPasswordHash;
        boolean passwordMatches = passwordEncoder.matches(request.getPassword(), hashToCheck);
        if (user == null || !passwordMatches) {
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
            throw new AppException(ErrorCode.STAFF_ONLY);
        }

        systemLogService.log(user, action, LogResult.SUCCESS);
        return user;
    }

    private LoginResponse buildLoginResponse(User user) {
        return buildLoginResponse(user, refreshTokenService.create(user));
    }

    private LoginResponse buildLoginResponse(User user, String refreshToken) {
        return LoginResponse.builder()
                .accessToken(tokenProvider.generateToken(user))
                .tokenType("Bearer")
                .expiresIn(tokenProvider.getJwtExpiration() / 1000)
                .refreshToken(refreshToken)
                .userId(user.getUserId())
                .username(user.getUsername())
                .fullName(resolveFullName(user))
                .role(user.getRole())
                .build();
    }

    private String resolveFullName(User user) {
        return switch (user.getRole()) {
            case COUNSELOR -> counselorRepository.findById(user.getUserId()).map(Counselor::getFullName).orElse(null);
            case STUDENT -> studentRepository.findById(user.getUserId()).map(Student::getFullName).orElse(null);
            default -> null;
        };
    }
}
