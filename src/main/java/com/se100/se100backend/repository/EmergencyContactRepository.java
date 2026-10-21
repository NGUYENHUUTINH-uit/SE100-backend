package com.se100.se100backend.repository;

import com.se100.se100backend.entity.EmergencyContact;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Repository
public interface EmergencyContactRepository extends JpaRepository<EmergencyContact, Integer> {

    /** Các sinh viên mà tài khoản CONTACT này đang đứng tên người liên hệ */
    @Query("""
            SELECT c FROM EmergencyContact c JOIN FETCH c.student s
            WHERE c.user.userId = :userId AND c.deletedAt IS NULL AND s.deletedAt IS NULL
            ORDER BY c.priority
            """)
    List<EmergencyContact> findActiveByUserId(@Param("userId") Integer userId);

    @Query("""
            SELECT c FROM EmergencyContact c JOIN FETCH c.student s
            WHERE c.user.userId IN :userIds AND c.deletedAt IS NULL AND s.deletedAt IS NULL
            ORDER BY c.priority
            """)
    List<EmergencyContact> findActiveByUserIdIn(@Param("userIds") Collection<Integer> userIds);

    /** Người liên hệ và lời mời (kể cả đã hết hạn nhưng chưa dọn) của một sinh viên */
    @Query("""
            SELECT c FROM EmergencyContact c
            WHERE c.student.studentId = :studentId AND c.deletedAt IS NULL
            ORDER BY c.priority
            """)
    List<EmergencyContact> findActiveByStudentId(@Param("studentId") Integer studentId);

    /** Dọn lời mời quá hạn để giải phóng thứ tự ưu tiên / số điện thoại cho lời mời mới */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE EmergencyContact c SET c.deletedAt = :now
            WHERE c.student.studentId = :studentId AND c.user IS NULL
              AND c.deletedAt IS NULL AND c.createdAt <= :invitedBefore
            """)
    int softDeleteExpiredInvitations(@Param("studentId") Integer studentId,
                                     @Param("invitedBefore") LocalDateTime invitedBefore,
                                     @Param("now") LocalDateTime now);
}
