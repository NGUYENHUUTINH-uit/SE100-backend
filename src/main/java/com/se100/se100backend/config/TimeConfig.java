package com.se100.se100backend.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;
import java.util.TimeZone;

/**
 * Múi giờ nghiệp vụ tập trung (mặc định Asia/Ho_Chi_Minh) để mọi kiểm tra ca trực,
 * giờ phục vụ và SLA SOS luôn nhất quán bất kể đồng hồ server/JVM hay thiết bị client.
 */
@Configuration
public class TimeConfig {

    public static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Value("${app.time-zone:Asia/Ho_Chi_Minh}")
    private String configuredTimeZone = "Asia/Ho_Chi_Minh";

    @PostConstruct
    public void initDefaultTimeZone() {
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneId.of(configuredTimeZone)));
    }

    @Bean
    public Clock appClock() {
        return Clock.system(ZoneId.of(configuredTimeZone));
    }
}
