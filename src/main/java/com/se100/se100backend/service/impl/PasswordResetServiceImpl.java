package com.se100.se100backend.service.impl;


import com.se100.se100backend.config.TimeConfig;import com.se100.se100backend.dto.ForgotPasswordRequest;
import com.se100.se100backend.dto.ForgotPasswordResponse;
import com.se100.se100backend.dto.ResetPasswordRequest;
import com.se100.se100backend.dto.VerifyPasswordResetOtpResponse;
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

@Service
public class PasswordResetServiceImpl implements PasswordResetService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int RESET_TOKEN_BYTES = 32;

    private final StudentRepository studentRepository;
    private final PasswordResetVerificationRepository verificationRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final RefreshTokenService refreshTokenService;
    private final TransactionTemplate transaction;
    private final int codeTtlMinutes;
    private final Duration resendCooldown;
    private final int maxAttempts;
    private final int tokenTtlMinutes;

    public PasswordResetServiceImpl(StudentRepository studentRepository,
                                    PasswordResetVerificationRepository verificationRepository,
                                    PasswordEncoder passwordEncoder,
                                    EmailService emailService,
                                    RefreshTokenService refreshTokenService,
                                    PlatformTransactionManager transactionManager,
                                    @Value("${app.password-reset.code-ttl-minutes:5}") int codeTtlMinutes,
                                    @Value("${app.password-reset.resend-cooldown-seconds:60}") long resendCooldownSeconds,
                                    @Value("${app.password-reset.max-attempts:5}") int maxAttempts,
                                    @Value("${app.password-reset.token-ttl-minutes:10}") int tokenTtlMinutes) {
        this.studentRepository = studentRepository;
        this.verificationRepository = verificationRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.refreshTokenService = refreshTokenService;
        this.transaction = new TransactionTemplate(transactionManager);
        this.codeTtlMinutes = codeTtlMinutes;
        this.resendCooldown = Duration.ofSeconds(resendCooldownSeconds);
        this.maxAttempts = maxAttempts;
        this.tokenTtlMinutes = tokenTtlMinutes;
    }

    /**
     * Ghi DB trong transaction, gửi email SAU khi commit để không giữ khóa DB trong lúc chờ SMTP.
     * Gửi thất bại thì xóa bản ghi vừa tạo, để sinh viên thử lại ngay mà không phải chờ hết cooldown.
     */
    @Override
    public Requested requestReset(ForgotPasswordRequest request) {
        Issued issued = transaction.execute(status -> issueCode(request));
        try {
            emailService.sendPasswordResetCode(issued.verification().getEmail(), issued.code(), codeTtlMinutes);
        } catch (AppException ex) {
            transaction.executeWithoutResult(status -> verificationRepository.deleteById(issued.verification().getResetId()));
            throw ex;
        }
        PasswordResetVerification v = issued.verification();
        LocalDateTime createdAt = v.getCreatedAt() != null ? v.getCreatedAt() : LocalDateTime.now(TimeConfig.DEFAULT_ZONE);
        return new Requested(issued.user(), ForgotPasswordResponse.builder()
                .email(v.getEmail())
                .codeExpiresAt(v.getExpiresAt())
                .resendAvailableAt(createdAt.plus(resendCooldown))
                .ttlSeconds(codeTtlMinutes * 60L)
                .build());
    }

    // noRollbackFor: số lần nhập sai phải được lưu lại dù request báo lỗi
    @Override
    @Transactional(noRollbackFor = AppException.class)
    public Verified verifyOtp(String email, String otp) {
        Student student = studentRepository.findActiveByEmail(email.trim())
                .filter(s -> Boolean.TRUE.equals(s.getIsEmailVerified()))
                .filter(s -> !s.getUser().isDeleted()
                        && s.getUser().getRole() == UserRole.STUDENT
                        && s.getUser().getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED));
        User user = student.getUser();

        LocalDateTime now = LocalDateTime.now(TimeConfig.DEFAULT_ZONE);
        List<PasswordResetVerification> usable = verificationRepository.lockUsableOtpByUserId(user.getUserId(), now);
        for (PasswordResetVerification v : usable) {
            if (passwordEncoder.matches(otp, v.getCodeHash())) {
                String rawResetToken = generateResetToken();
                LocalDateTime tokenExpiresAt = now.plusMinutes(tokenTtlMinutes);
                v.setVerifiedAt(now);
                v.setResetTokenHash(hash(rawResetToken));
                v.setResetTokenExpiresAt(tokenExpiresAt);
                return new Verified(user, VerifyPasswordResetOtpResponse.builder()
                        .email(student.getEmail())
                        .resetToken(rawResetToken)
                        .resetTokenExpiresAt(tokenExpiresAt)
                        .build());
            }
        }
        for (PasswordResetVerification v : usable) {
            v.setAttempts(v.getAttempts() + 1);
            if (v.getAttempts() >= maxAttempts) {
                v.setExpiresAt(now);
            }
        }
        throw new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED);
    }

    @Override
    @Transactional
    public User resetPassword(ResetPasswordRequest request) {
        if (!request.getNewPassword().equals(request.getConfirmNewPassword())) {
            throw new AppException(ErrorCode.PASSWORD_CONFIRM_MISMATCH);
        }

        LocalDateTime now = LocalDateTime.now(TimeConfig.DEFAULT_ZONE);
        PasswordResetVerification v = verificationRepository.findByResetTokenHashForUpdate(hash(request.getResetToken().trim()))
                .orElseThrow(() -> new AppException(ErrorCode.RESET_TOKEN_INVALID_OR_EXPIRED));

        User user = v.getUser();
        boolean tokenValid = v.getEmail().equalsIgnoreCase(request.getEmail().trim())
                && v.getVerifiedAt() != null
                && v.getConsumedAt() == null
                && v.getResetTokenExpiresAt() != null
                && v.getResetTokenExpiresAt().isAfter(now)
                && user != null
                && !user.isDeleted()
                && user.getRole() == UserRole.STUDENT
                && user.getStatus() == UserStatus.ACTIVE;
        if (!tokenValid) {
            throw new AppException(ErrorCode.RESET_TOKEN_INVALID_OR_EXPIRED);
        }

        if (passwordEncoder.matches(request.getNewPassword(), user.getPasswordHash())) {
            throw new AppException(ErrorCode.PASSWORD_SAME_AS_OLD);
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        v.setConsumedAt(now);
        verificationRepository.expireActiveChallenges(user.getUserId(), now);

        if (!Boolean.FALSE.equals(request.getLogoutAllDevices())) {
            refreshTokenService.revokeAll(user.getUserId());
        }
        return user;
    }

    private Issued issueCode(ForgotPasswordRequest request) {
        String studentCode = request.getStudentCode().trim();
        String email = request.getEmail().trim().toLowerCase();

        Student student = studentRepository.findActiveByStudentCode(studentCode)
                .filter(s -> s.getEmail() != null && s.getEmail().equalsIgnoreCase(email))
                .orElseThrow(() -> new AppException(ErrorCode.PASSWORD_RESET_ACCOUNT_NOT_FOUND));

        User user = student.getUser();
        if (user == null || user.isDeleted() || user.getRole() != UserRole.STUDENT) {
            throw new AppException(ErrorCode.PASSWORD_RESET_ACCOUNT_NOT_FOUND);
        }
        if (user.getStatus() == UserStatus.PENDING || !Boolean.TRUE.equals(student.getIsEmailVerified())) {
            throw new AppException(ErrorCode.ACCOUNT_NOT_ACTIVATED);
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new AppException(ErrorCode.ACCOUNT_LOCKED);
        }

        LocalDateTime now = LocalDateTime.now(TimeConfig.DEFAULT_ZONE);
        verificationRepository.findTopByUserUserIdOrderByCreatedAtDesc(user.getUserId())
                .map(last -> last.getCreatedAt().plus(resendCooldown))
                .filter(availableAt -> availableAt.isAfter(now))
                .ifPresent(availableAt -> {
                    long seconds = Duration.between(now, availableAt).toSeconds() + 1;
                    throw new AppException(ErrorCode.OTP_RESEND_TOO_SOON,
                            "Vui lòng đợi " + seconds + " giây trước khi yêu cầu mã xác minh mới");
                });

        verificationRepository.expireActiveChallenges(user.getUserId(), now);
        String code = "%06d".formatted(RANDOM.nextInt(1_000_000));
        PasswordResetVerification verification = verificationRepository.save(PasswordResetVerification.builder()
                .user(user)
                .email(student.getEmail())
                .codeHash(passwordEncoder.encode(code))
                .expiresAt(now.plusMinutes(codeTtlMinutes))
                .build());
        return new Issued(user, verification, code);
    }

    private static String generateResetToken() {
        byte[] bytes = new byte[RESET_TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 không khả dụng", ex);
        }
    }

    private record Issued(User user, PasswordResetVerification verification, String code) {
    }
}
