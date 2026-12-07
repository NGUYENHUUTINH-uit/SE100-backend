package com.se100.se100backend.service.impl;

import com.se100.se100backend.service.SchedulerLockService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class PostgresSchedulerLockService implements SchedulerLockService {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public boolean tryAcquireTransactionLock(long lockKey) {
        if (entityManager == null) {
            return true;
        }
        try {
            Object raw = entityManager.createNativeQuery("SELECT pg_try_advisory_xact_lock(:key)")
                    .setParameter("key", lockKey)
                    .getSingleResult();
            return Boolean.TRUE.equals(raw);
        } catch (Exception ex) {
            // Dự phòng cho test H2/SQLite không hỗ trợ pg_try_advisory_xact_lock
            log.debug("[SchedulerLock] Không thể gọi pg_try_advisory_xact_lock({}), cho phép chạy tiếp: {}",
                    lockKey, ex.getMessage());
            return true;
        }
    }
}
