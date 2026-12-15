package com.se100.se100backend.service.impl;


import com.se100.se100backend.config.TimeConfig;import com.se100.se100backend.dto.RegisterRequest;
import com.se100.se100backend.dto.RegisterResponse;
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
import com.se100.se100backend.util.PhoneNumberNormalizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class StudentRegistrationServiceImpl implements StudentRegistrationService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final StudentRosterRepository rosterRepository;
    private final StudentRepository studentRepository;
    private final UserRepository userRepository;
    private final EmailVerificationRepository verificationRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final StudentConsentService consentService;
    private final TransactionTemplate transaction;
    private final int codeTtlMinutes;
    private final Duration resendCooldown;
    private final int maxAttempts;

    public StudentRegistrationServiceImpl(StudentRosterRepository rosterRepository,
                                          StudentRepository studentRepository,
                                          UserRepository userRepository,
                                          EmailVerificationRepository verificationRepository,
                                          PasswordEncoder passwordEncoder,
                                          EmailService emailService,
                                          StudentConsentService consentService,
                                          PlatformTransactionManager transactionManager,
                                          @Value("${app.student-registration.code-ttl-minutes:10}") int codeTtlMinutes,
                                          @Value("${app.student-registration.resend-cooldown-seconds:60}") long resendCooldownSeconds,
                                          @Value("${app.student-registration.max-attempts:5}") int maxAttempts) {
        this.rosterRepository = rosterRepository;
        this.studentRepository = studentRepository;
        this.userRepository = userRepository;
        this.verificationRepository = verificationRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.consentService = consentService;
        this.transaction = new TransactionTemplate(transactionManager);
        this.codeTtlMinutes = codeTtlMinutes;
        this.resendCooldown = Duration.ofSeconds(resendCooldownSeconds);
        this.maxAttempts = maxAttempts;
    }

    /**
     * Ghi DB trong transaction, gửi email SAU khi commit để không giữ khóa DB trong lúc chờ SMTP.
     * Gửi thất bại thì xóa mã vừa tạo, để sinh viên thử lại ngay mà không phải chờ hết thời gian chờ.
     */
    @Override
    public Started start(RegisterRequest request) {
        Issued issued = transaction.execute(status -> issueCode(request));
        try {
            emailService.sendRegistrationCode(issued.verification().getEmail(), issued.code(), codeTtlMinutes);
        } catch (AppException ex) {
            transaction.executeWithoutResult(status -> verificationRepository.deleteById(issued.verification().getVerificationId()));
            throw ex;
        }
        EmailVerification v = issued.verification();
        return new Started(issued.user(), RegisterResponse.builder()
                .email(v.getEmail())
                .codeExpiresAt(v.getExpiresAt())
                .resendAvailableAt(v.getCreatedAt().plus(resendCooldown))
                .build());
    }

    // noRollbackFor: số lần nhập sai phải được lưu lại dù request báo lỗi
    @Override
    @Transactional(noRollbackFor = AppException.class)
    public User verify(String email, String otp, String rawPassword, Set<ConsentScope> consentScopes, String policyVersion) {
        // Kiểm tra trước khi đụng tới mã, để thiếu chấp thuận không bị tính là nhập sai mã
        if (consentScopes == null || !consentScopes.containsAll(EnumSet.allOf(ConsentScope.class))) {
            throw new AppException(ErrorCode.STUDENT_NOT_VERIFIED, "Cần đồng ý đủ 4 phạm vi sử dụng dữ liệu để kích hoạt tài khoản");
        }
        Student student = studentRepository.findByEmailIgnoreCase(email.trim())
                .filter(s -> s.getDeletedAt() == null && !Boolean.TRUE.equals(s.getIsEmailVerified()))
                .filter(s -> s.getUser().getStatus() == UserStatus.PENDING)
                .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED));
        User user = student.getUser();

        LocalDateTime now = LocalDateTime.now(TimeConfig.DEFAULT_ZONE);
        List<EmailVerification> usable = verificationRepository.lockUsableByUserId(user.getUserId(), now);
        for (EmailVerification v : usable) {
            if (passwordEncoder.matches(otp, v.getCodeHash())) {
                v.setVerifiedAt(now);
                student.setIsEmailVerified(true);
                consentService.grant(user, consentScopes, policyVersion);
                // Trigger fn_student_activation đọc Students và Student_Consents khi Users chuyển sang ACTIVE:
                // phải ghi hai bảng đó xuống DB TRƯỚC khi đổi trạng thái tài khoản
                studentRepository.flush();
                user.setPasswordHash(passwordEncoder.encode(rawPassword));
                user.setStatus(UserStatus.ACTIVE);
                return user;
            }
        }
        for (EmailVerification v : usable) {
            v.setAttempts(v.getAttempts() + 1);
            if (v.getAttempts() >= maxAttempts) {
                v.setExpiresAt(now);
            }
        }
        throw new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED);
    }

    private Issued issueCode(RegisterRequest request) {
        String studentCode = request.getStudentCode().trim();
        String email = request.getEmail().trim().toLowerCase();
        String phone = null;
        if (StringUtils.hasText(request.getPhoneNumber())) {
            phone = PhoneNumberNormalizer.normalize(request.getPhoneNumber())
                    .orElseThrow(() -> new AppException(ErrorCode.PHONE_INVALID));
        }

        StudentRoster roster = rosterRepository.findByStudentCodeAndSchoolEmailIgnoreCase(studentCode, email)
                .orElseThrow(() -> new AppException(ErrorCode.STUDENT_ROSTER_NOT_FOUND));
        // Lưu đúng như Roster: DB có FK (StudentCode, Email) -> Student_Roster phân biệt hoa thường
        studentCode = roster.getStudentCode();
        email = roster.getSchoolEmail();

        User user = findPendingOrCreate(roster, studentCode, email, request.getFullName(), phone);

        LocalDateTime now = LocalDateTime.now(TimeConfig.DEFAULT_ZONE);
        verificationRepository.findTopByUserUserIdOrderByCreatedAtDesc(user.getUserId())
                .map(last -> last.getCreatedAt().plus(resendCooldown))
                .filter(availableAt -> availableAt.isAfter(now))
                .ifPresent(availableAt -> {
                    long seconds = Duration.between(now, availableAt).toSeconds() + 1;
                    throw new AppException(ErrorCode.OTP_RESEND_TOO_SOON,
                            "Vui lòng đợi " + seconds + " giây trước khi yêu cầu mã xác minh mới");
                });

        verificationRepository.expireActiveCodes(user.getUserId(), now);
        String code = "%06d".formatted(RANDOM.nextInt(1_000_000));
        EmailVerification verification = verificationRepository.save(EmailVerification.builder()
                .user(user)
                .email(email)
                .codeHash(passwordEncoder.encode(code))
                .expiresAt(now.plusMinutes(codeTtlMinutes))
                .build());
        return new Issued(user, verification, code);
    }

    /**
     * Đã có tài khoản chờ xác minh cho đúng MSSV + email thì dùng lại (gửi lại mã).
     * Không đổi gì trên tài khoản cũ: mật khẩu chỉ được đặt khi xác minh xong.
     */
    private User findPendingOrCreate(StudentRoster roster, String studentCode, String email, String fullName, String phone) {
        Student existing = studentRepository.findByStudentCode(studentCode)
                .or(() -> studentRepository.findByEmailIgnoreCase(email))
                .orElse(null);
        if (existing != null) {
            boolean samePending = existing.getDeletedAt() == null
                    && studentCode.equals(existing.getStudentCode())
                    && email.equalsIgnoreCase(existing.getEmail())
                    && !Boolean.TRUE.equals(existing.getIsEmailVerified())
                    && existing.getUser().getStatus() == UserStatus.PENDING;
            if (!samePending) {
                throw new AppException(ErrorCode.STUDENT_ALREADY_REGISTERED);
            }
            return existing.getUser();
        }
        if (userRepository.existsByUsername(studentCode)) {
            throw new AppException(ErrorCode.USER_EXISTED);
        }

        // Mật khẩu tạm ngẫu nhiên không ai biết (DB bắt buộc là hash bcrypt); mật khẩu thật đặt ở bước xác minh
        User user = userRepository.saveAndFlush(User.builder()
                .username(studentCode)
                .passwordHash(passwordEncoder.encode(UUID.randomUUID().toString()))
                .role(UserRole.STUDENT)
                .status(UserStatus.PENDING)
                .build());

        String resolvedPhone = phone;
        if (!StringUtils.hasText(resolvedPhone) && StringUtils.hasText(roster.getPhoneNumber())) {
            resolvedPhone = PhoneNumberNormalizer.normalize(roster.getPhoneNumber()).orElse(null);
        }

        studentRepository.save(Student.builder()
                .user(user)
                .studentCode(studentCode)
                .fullName(StringUtils.hasText(fullName) ? fullName.trim()
                        : StringUtils.hasText(roster.getFullName()) ? roster.getFullName() : studentCode)
                .email(email)
                .phoneNumber(resolvedPhone)
                .dateOfBirth(roster.getDateOfBirth())
                .gender(roster.getGender())
                .university(StringUtils.hasText(roster.getUniversity()) ? roster.getUniversity() : "Trường ĐH Công nghệ Thông tin")
                .faculty(roster.getFaculty())
                .major(roster.getMajor())
                .admissionYear(roster.getAdmissionYear())
                .currentAddress(roster.getHomeAddress())
                .isEmailVerified(false)
                .isPhoneVerified(false)
                .build());
        return user;
    }

    private record Issued(User user, EmailVerification verification, String code) {
    }
}
