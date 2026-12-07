package com.se100.se100backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Múi giờ nghiệp vụ tập trung (mặc định Asia/Ho_Chi_Minh) để mọi kiểm tra ca trực,
 * giờ phục vụ và SLA SOS luôn nhất quán bất kể đồng hồ server/JVM hay thiết bị client.
 */
@Configuration
public class TimeConfig {

    public static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Bean
    public Clock appClock(@Value("${app.time-zone:Asia/Ho_Chi_Minh}") String timeZone) {
        return Clock.system(ZoneId.of(timeZone));
    }
}
