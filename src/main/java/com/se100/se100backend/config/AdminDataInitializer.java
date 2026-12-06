package com.se100.se100backend.config;

import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Khởi tạo tài khoản Quản trị viên (Root Admin) mặc định nếu cơ sở dữ liệu chưa có.
 * Giúp đội ngũ Web đăng nhập và quản lý tài khoản chuyên viên theo đúng kiến trúc.
 */
@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
public class AdminDataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    // Chỉ dùng khi tạo admin lần đầu; đổi qua ADMIN_INITIAL_PASSWORD và đổi lại sau khi đăng nhập
    @Value("${app.admin.initial-password}")
    private String initialPassword;

    @Override
    @Transactional
    public void run(String... args) {
        String adminUsername = "admin";
        // Không đặt lại mật khẩu admin đã có: trước đây mỗi lần khởi động đều ghi đè bằng mật khẩu công khai
        if (userRepository.findByUsername(adminUsername).isPresent()) {
            return;
        }
        userRepository.save(User.builder()
                .username(adminUsername)
                .passwordHash(passwordEncoder.encode(initialPassword))
                .role(UserRole.ADMIN)
                .status(UserStatus.ACTIVE)
                .build());
        log.warn(">>> [DataInit] Đã tạo tài khoản Quản trị viên mặc định 'admin'. Hãy đổi mật khẩu sau lần đăng nhập đầu.");
    }
}
