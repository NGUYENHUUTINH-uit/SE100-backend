package com.se100.se100backend.service;

/**
 * Khóa phân tán mức giao dịch cho các bộ lập lịch chạy nền (multi-node safe).
 */
public interface SchedulerLockService {

    /**
     * Cố gắng giữ khóa trong phạm vi giao dịch hiện tại.
     * Trả về {@code false} nếu node khác đang chạy tác vụ cùng khóa.
     */
    boolean tryAcquireTransactionLock(long lockKey);
}
