package com.se100.se100backend.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chống dò mật khẩu: sai {@value #MAX_FAILURES} lần liên tiếp thì khóa đăng nhập tài khoản đó trong 15 phút.
 * shortcut: đếm trong bộ nhớ, mất khi khởi động lại và không chia sẻ giữa nhiều instance; chạy nhiều instance thì chuyển sang DB/Redis.
 */
public class LoginAttemptLimiter {

    public static final int MAX_FAILURES = 5;
    public static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private record State(int failures, Instant lockedUntil) {}

    private final Map<Integer, State> states = new ConcurrentHashMap<>();
    private final Clock clock;

    public LoginAttemptLimiter() {
        this(Clock.systemUTC());
    }

    LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    public boolean isLocked(Integer userId) {
        State state = states.get(userId);
        return state != null && state.lockedUntil() != null && clock.instant().isBefore(state.lockedUntil());
    }

    public void recordFailure(Integer userId) {
        states.compute(userId, (id, state) -> {
            Instant now = clock.instant();
            boolean lockExpired = state != null && state.lockedUntil() != null && !now.isBefore(state.lockedUntil());
            int failures = state == null || lockExpired ? 1 : state.failures() + 1;
            return new State(failures, failures >= MAX_FAILURES ? now.plus(LOCK_DURATION) : null);
        });
    }

    public void recordSuccess(Integer userId) {
        states.remove(userId);
    }
}
