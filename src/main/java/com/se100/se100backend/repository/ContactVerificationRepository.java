package com.se100.se100backend.repository;

import com.se100.se100backend.entity.ContactVerification;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ContactVerificationRepository extends JpaRepository<ContactVerification, Integer> {

    /**
     * Mã OTP còn dùng được cho một số điện thoại: mã chưa dùng, chưa hết hạn, thuộc lời mời
     * chưa chấp nhận / chưa thu hồi / còn hạn. Khóa dòng để đếm số lần nhập sai chính xác khi bị dò song song.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT v FROM ContactVerification v JOIN FETCH v.contact c
            WHERE v.phoneNumber = :phoneNumber AND v.verifiedAt IS NULL AND v.expiresAt > :now
              AND c.deletedAt IS NULL AND c.user IS NULL AND c.createdAt > :invitedAfter
            """)
    List<ContactVerification> lockUsableCodes(@Param("phoneNumber") String phoneNumber,
                                              @Param("now") LocalDateTime now,
                                              @Param("invitedAfter") LocalDateTime invitedAfter);

    /** Vô hiệu các mã còn hạn của lời mời (khi tạo mã mới hoặc thu hồi lời mời) */
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE ContactVerification v SET v.expiresAt = :now
            WHERE v.contact.contactId = :contactId AND v.verifiedAt IS NULL AND v.expiresAt > :now
            """)
    int expireActiveCodes(@Param("contactId") Integer contactId, @Param("now") LocalDateTime now);
}
