package com.se100.se100backend.repository;

import com.se100.se100backend.entity.PasswordResetVerification;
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
public interface PasswordResetVerificationRepository extends JpaRepository<PasswordResetVerification, Integer> {

    /** Khóa dòng để đếm chính xác số lần nhập sai OTP khi gửi song song */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT v FROM PasswordResetVerification v
            WHERE v.user.userId = :userId
              AND v.verifiedAt IS NULL
              AND v.consumedAt IS NULL
              AND v.expiresAt > :now
            """)
    List<PasswordResetVerification> lockUsableOtpByUserId(@Param("userId") Integer userId, @Param("now") LocalDateTime now);

    /** Bản ghi gửi mã gần nhất để áp dụng cooldown giữa hai lần yêu cầu OTP */
    Optional<PasswordResetVerification> findTopByUserUserIdOrderByCreatedAtDesc(Integer userId);

    /** Hủy toàn bộ mã OTP và reset token chưa dùng trước đó khi phát sinh yêu cầu mới hoặc hoàn tất đổi mật khẩu */
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE PasswordResetVerification v
            SET v.expiresAt = CASE WHEN v.expiresAt > :now THEN :now ELSE v.expiresAt END,
                v.resetTokenExpiresAt = CASE WHEN v.resetTokenExpiresAt IS NOT NULL AND v.resetTokenExpiresAt > :now THEN :now ELSE v.resetTokenExpiresAt END
            WHERE v.user.userId = :userId
              AND v.consumedAt IS NULL
              AND (v.expiresAt > :now OR (v.resetTokenExpiresAt IS NOT NULL AND v.resetTokenExpiresAt > :now))
            """)
    int expireActiveChallenges(@Param("userId") Integer userId, @Param("now") LocalDateTime now);

    /** Khóa bản ghi theo reset token hash để đảm bảo token chỉ dùng duy nhất một lần */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT v FROM PasswordResetVerification v
            JOIN FETCH v.user
            WHERE v.resetTokenHash = :tokenHash
            """)
    Optional<PasswordResetVerification> findByResetTokenHashForUpdate(@Param("tokenHash") String tokenHash);
}
