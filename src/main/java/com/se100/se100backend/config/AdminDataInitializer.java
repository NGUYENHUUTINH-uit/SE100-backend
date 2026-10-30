package com.se100.se100backend.config;

import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Khởi tạo tài khoản Quản trị viên (Root Admin) mặc định nếu cơ sở dữ liệu chưa có.
 * Giúp đội ngũ Web đăng nhập và quản lý tài khoản chuyên viên theo đúng kiến trúc.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminDataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(String... args) {
        String adminUsername = "admin";
        java.util.Optional<User> existingAdmin = userRepository.findByUsername(adminUsername);
        if (existingAdmin.isEmpty()) {
            User admin = User.builder()
                    .username(adminUsername)
                    .passwordHash(passwordEncoder.encode("Admin@2026"))
                    .role(UserRole.ADMIN)
                    .status(UserStatus.ACTIVE)
                    .build();
            userRepository.save(admin);
            log.info(">>> [DataInit] Đã tạo tài khoản Quản trị viên mặc định: username='admin', role='ADMIN'");
        } else {
            User admin = existingAdmin.get();
            admin.setPasswordHash(passwordEncoder.encode("Admin@2026"));
            admin.setRole(UserRole.ADMIN);
            admin.setStatus(UserStatus.ACTIVE);
            admin.setDeletedAt(null);
            userRepository.save(admin);
            log.info(">>> [DataInit] Đã đồng bộ tài khoản admin: password='Admin@2026', role='ADMIN', status='ACTIVE'");
        }
    }
}
