package com.se100.se100backend.repository;

import com.se100.se100backend.entity.EmailVerification;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Integer> {

    /** Khóa dòng để đếm số lần nhập sai chính xác khi bị dò mã song song */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT v FROM EmailVerification v
            WHERE v.user.userId = :userId AND v.verifiedAt IS NULL AND v.expiresAt > :now
            """)
    List<EmailVerification> lockUsableByUserId(@Param("userId") Integer userId, @Param("now") LocalDateTime now);

    /** Mã gửi gần nhất, để áp dụng thời gian chờ giữa hai lần gửi */
    Optional<EmailVerification> findTopByUserUserIdOrderByCreatedAtDesc(Integer userId);

    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE EmailVerification v SET v.expiresAt = :now
            WHERE v.user.userId = :userId AND v.verifiedAt IS NULL AND v.expiresAt > :now
            """)
    int expireActiveCodes(@Param("userId") Integer userId, @Param("now") LocalDateTime now);
}
