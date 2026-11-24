package com.se100.se100backend.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

/**
 * Tự động đồng bộ schema CSDL và dữ liệu danh sách sinh viên lên Neon PostgreSQL khi ứng dụng khởi động.
 * Đảm bảo các cột mới thêm vào "Student_Roster" luôn sẵn sàng mà không cần chạy SQL thủ công.
 */
@Slf4j
@Component
@Order(3)
@RequiredArgsConstructor
public class DatabaseMigrationInitializer implements CommandLineRunner {

    private final DataSource dataSource;

    @Override
    public void run(String... args) {
        if (dataSource == null) {
            return;
        }
        runScript("db/V9__student_roster_full_profile.sql", true);
        runScript("db/V10__surveys_schema_and_seed.sql", false);
        runScript("db/V11__appointment_reason_location.sql", false);
    }

    private void runScript(String location, boolean continueOnError) {
        try {
            ClassPathResource script = new ClassPathResource(location);
            if (!script.exists()) {
                return;
            }
            ResourceDatabasePopulator populator = new ResourceDatabasePopulator();
            populator.addScript(script);
            populator.setContinueOnError(continueOnError);
            populator.execute(dataSource);
            log.info(">>> [Migration] Đã tự động cập nhật schema và dữ liệu {} lên Neon CSDL thành công!", location);
        } catch (Exception e) {
            log.warn(">>> [Migration] Ghi chú chạy migration {}: {}", location, e.getMessage());
        }
    }
}
