package com.se100.se100backend.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chống dò mật khẩu: sai {@value #MAX_FAILURES} lần liên tiếp thì khóa đăng nhập theo khóa đó trong 15 phút.
 * Khóa là chuỗi do nơi gọi đặt (tài khoản thật hoặc tên đăng nhập không tồn tại), để cả hai bị khóa giống nhau.
 * shortcut: đếm trong bộ nhớ, mất khi khởi động lại và không chia sẻ giữa nhiều instance; chạy nhiều instance thì chuyển sang DB/Redis.
 */
public class LoginAttemptLimiter {

    public static final int MAX_FAILURES = 5;
    public static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    static final int MAX_ENTRIES = 10_000;

    private record State(int failures, Instant lockedUntil) {}

    private final Map<String, State> states = new ConcurrentHashMap<>();
    private final Clock clock;

    public LoginAttemptLimiter() {
        this(Clock.systemUTC());
    }

    LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    public boolean isLocked(String key) {
        State state = states.get(key);
        return state != null && state.lockedUntil() != null && clock.instant().isBefore(state.lockedUntil());
    }

    public void recordFailure(String key) {
        // Tên đăng nhập ngẫu nhiên cũng tạo mục mới: dọn mục không còn khóa khi bảng phình to
        if (states.size() > MAX_ENTRIES) {
            Instant now = clock.instant();
            states.values().removeIf(st -> st.lockedUntil() == null || !now.isBefore(st.lockedUntil()));
        }
        states.compute(key, (id, state) -> {
            Instant now = clock.instant();
            boolean lockExpired = state != null && state.lockedUntil() != null && !now.isBefore(state.lockedUntil());
            int failures = state == null || lockExpired ? 1 : state.failures() + 1;
            return new State(failures, failures >= MAX_FAILURES ? now.plus(LOCK_DURATION) : null);
        });
    }

    public void recordSuccess(String key) {
        states.remove(key);
    }
}
