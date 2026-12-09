package com.se100.se100backend.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class LoginAttemptLimiterTest {

    private static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-05T00:00:00Z");
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Test
    void locksAfterFiveFailuresUntilFifteenMinutesPass() {
        MutableClock clock = new MutableClock();
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(clock);

        for (int i = 0; i < LoginAttemptLimiter.MAX_FAILURES - 1; i++) limiter.recordFailure("u:7");
        assertThat(limiter.isLocked("u:7")).isFalse();
        limiter.recordFailure("u:7");
        assertThat(limiter.isLocked("u:7")).isTrue();
        assertThat(limiter.isLocked("u:8")).isFalse(); // tài khoản khác không bị ảnh hưởng

        clock.now = clock.now.plus(LoginAttemptLimiter.LOCK_DURATION);
        assertThat(limiter.isLocked("u:7")).isFalse();
        limiter.recordFailure("u:7"); // hết khóa thì đếm lại từ đầu
        assertThat(limiter.isLocked("u:7")).isFalse();
    }

    @Test
    void successResetsCounter() {
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(new MutableClock());
        for (int i = 0; i < LoginAttemptLimiter.MAX_FAILURES - 1; i++) limiter.recordFailure("u:7");
        limiter.recordSuccess("u:7");
        limiter.recordFailure("u:7");
        assertThat(limiter.isLocked("u:7")).isFalse();
    }
}
