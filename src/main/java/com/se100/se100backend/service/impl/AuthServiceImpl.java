package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.LoginRequest;
import com.se100.se100backend.dto.LoginResponse;
import com.se100.se100backend.dto.RegisterRequest;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.StudentRoster;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.StudentRepository;
import com.se100.se100backend.repository.StudentRosterRepository;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.JwtTokenProvider;
import com.se100.se100backend.service.AuthService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final StudentRosterRepository studentRosterRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;

    public AuthServiceImpl(UserRepository userRepository,
                           StudentRepository studentRepository,
                           StudentRosterRepository studentRosterRepository,
                           PasswordEncoder passwordEncoder,
                           JwtTokenProvider tokenProvider) {
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.studentRosterRepository = studentRosterRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenProvider = tokenProvider;
    }

    @Override
    @Transactional
    public void register(RegisterRequest request) {
        // 1. Kiểm tra username đã tồn tại trong hệ thống chưa
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new AppException(ErrorCode.USER_EXISTED);
        }

        String studentCode = request.getStudentCode().trim();
        String email = request.getEmail().trim().toLowerCase();

        // 2. Đối soát thông tin với danh sách trường cung cấp (Student_Roster)
        StudentRoster roster = studentRosterRepository.findByStudentCodeAndSchoolEmail(studentCode, email)
                .orElseThrow(() -> new AppException(ErrorCode.STUDENT_ROSTER_NOT_FOUND));

        // 3. Kiểm tra MSSV hoặc Email này đã đăng ký tài khoản trước đó chưa
        if (studentRepository.existsByStudentCode(studentCode) || studentRepository.existsByEmail(email)) {
            throw new AppException(ErrorCode.STUDENT_ALREADY_REGISTERED);
        }

        // 4. Tạo bản ghi User (băm mật khẩu với BCrypt)
        User user = User.builder()
                .username(request.getUsername())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .role(UserRole.STUDENT)
                .status(UserStatus.ACTIVE)
                .build();
        User savedUser = userRepository.save(user);

        // 5. Tạo bản ghi Student liên kết với User
        String resolvedFullName = (request.getFullName() != null && !request.getFullName().isBlank())
                ? request.getFullName().trim()
                : (roster.getFullName() != null ? roster.getFullName() : studentCode);

        Student student = Student.builder()
                .studentId(savedUser.getUserId())
                .user(savedUser)
                .studentCode(studentCode)
                .fullName(resolvedFullName)
                .email(email)
                .phoneNumber(request.getPhoneNumber() != null ? request.getPhoneNumber().trim() : null)
                .isEmailVerified(true)
                .isPhoneVerified(false)
                .build();
        studentRepository.save(student);
    }

    @Override
    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByUsername(request.getUsername())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new AppException(ErrorCode.UNAUTHENTICATED, "Mật khẩu không chính xác");
        }

        String token = tokenProvider.generateToken(user);

        String fullName = user.getUsername();
        String studentCode = null;

        if (user.getRole() == UserRole.STUDENT) {
            Student student = studentRepository.findById(user.getUserId()).orElse(null);
            if (student != null) {
                fullName = student.getFullName();
                studentCode = student.getStudentCode();
            }
        }

        return LoginResponse.builder()
                .accessToken(token)
                .tokenType("Bearer")
                .userId(user.getUserId())
                .username(user.getUsername())
                .role(user.getRole())
                .fullName(fullName)
                .studentCode(studentCode)
                .build();
    }
}
