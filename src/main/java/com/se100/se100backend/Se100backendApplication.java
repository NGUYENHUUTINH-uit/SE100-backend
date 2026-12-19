package com.se100.se100backend;

import io.github.cdimascio.dotenv.Dotenv;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

@SpringBootApplication
@EnableJpaAuditing(dateTimeProviderRef = "appDateTimeProvider")
@EnableScheduling
@EnableAsync
public class Se100backendApplication {

	@Bean(name = "appDateTimeProvider")
	DateTimeProvider appDateTimeProvider(@Value("${app.time-zone:Asia/Ho_Chi_Minh}") String configuredTimeZone) {
		ZoneId zone = ZoneId.of(configuredTimeZone);
		return () -> Optional.of(LocalDateTime.now(zone));
	}

	public static void main(String[] args) {
		// Nạp các biến trong file .env vào System Properties trước khi Spring khởi động
		Dotenv dotenv = Dotenv.configure()
				.ignoreIfMissing() // Không báo lỗi nếu chạy trên môi trường không có file .env (ví dụ Production Cloud)
				.load();

		dotenv.entries().forEach(entry -> {
			// Chỉ set nếu môi trường chưa có biến này (ưu tiên biến môi trường thật của máy/server)
			if (System.getProperty(entry.getKey()) == null && System.getenv(entry.getKey()) == null) {
				System.setProperty(entry.getKey(), entry.getValue());
			}
		});

		// LocalDateTime trong app và LOCALTIMESTAMP trong trigger DB phải cùng múi giờ (xem app.time-zone)
		java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(appTimeZone()));

		SpringApplication.run(Se100backendApplication.class, args);
	}

	static String appTimeZone() {
		String zone = System.getenv("APP_TIME_ZONE");
		if (zone == null || zone.isBlank()) {
			zone = System.getProperty("APP_TIME_ZONE", "Asia/Ho_Chi_Minh");
		}
		return zone;
	}

}
