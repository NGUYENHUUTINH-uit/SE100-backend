package com.se100.se100backend.config;

import com.se100.se100backend.Se100backendApplication;
import org.junit.jupiter.api.Test;
import org.springframework.data.auditing.DateTimeProvider;

import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAccessor;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;

class TimeConfigTest {

    @Test
    void appDateTimeProvider_usesConfiguredVietnamZoneEvenWhenJvmIsUtc() throws Exception {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            Se100backendApplication app = new Se100backendApplication();
            Method method = Se100backendApplication.class.getDeclaredMethod("appDateTimeProvider", String.class);
            method.setAccessible(true);
            DateTimeProvider provider = (DateTimeProvider) method.invoke(app, "Asia/Ho_Chi_Minh");

            LocalDateTime expectedBefore = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));
            TemporalAccessor actual = provider.getNow().orElseThrow();
            LocalDateTime expectedAfter = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));

            assertThat(actual).isInstanceOf(LocalDateTime.class);
            LocalDateTime actualLdt = (LocalDateTime) actual;
            assertThat(actualLdt)
                    .isAfterOrEqualTo(expectedBefore.minus(Duration.ofSeconds(1)))
                    .isBeforeOrEqualTo(expectedAfter.plus(Duration.ofSeconds(1)));
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    void appClock_usesVietnamZone() {
        TimeConfig config = new TimeConfig();
        Clock clock = config.appClock();
        assertThat(clock.getZone()).isEqualTo(ZoneId.of("Asia/Ho_Chi_Minh"));
    }
}
